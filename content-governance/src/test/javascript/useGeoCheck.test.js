// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {act, renderHook, waitFor} from '@testing-library/react';
import {useGeoCheck} from '../../javascript/geo/useGeoCheck.js';
import {runCrawlerCheck} from '../../javascript/geo/api/crawlerCheck.js';
import {fetchPageCitations} from '../../javascript/geo/api/citations.js';

// The translation function keeps its identity across renders, as react-i18next's does
const i18n = vi.hoisted(() => ({t: key => `geo.${key}`}));
vi.mock('../../javascript/common/i18n.js', () => ({useGovernanceTranslation: () => i18n}));
vi.mock('../../javascript/geo/api/crawlerCheck.js', () => ({runCrawlerCheck: vi.fn()}));
vi.mock('../../javascript/geo/api/citations.js', () => ({fetchPageCitations: vi.fn()}));

const PATH = '/sites/digitall/home';
const CACHE_KEY = `content-governance:geo:8:en:${PATH}`;
const REPORT = {score: 80, bots: [{name: 'GPTBot', allowed: true}]};

const failure = code => Object.assign(new Error(String(code)), {code});

const renderCheck = (props = {}) => renderHook(p => useGeoCheck(p), {
    initialProps: {path: PATH, language: 'en', active: true, citationsOn: true, ...props}
});

beforeEach(() => {
    globalThis.localStorage.clear();
    fetchPageCitations.mockResolvedValue({configured: true, citations: []});
    vi.spyOn(console, 'debug').mockImplementation(() => {});
});

afterEach(() => {
    vi.clearAllMocks();
    vi.restoreAllMocks();
});

describe('useGeoCheck report', () => {
    it('waits for the editor to run the check, which fetches the public page once per crawler', () => {
        const {result} = renderCheck();

        expect(result.current).toMatchObject({report: null, ranAt: null, runs: 0, phase: 'idle', error: null});
        expect(runCrawlerCheck).not.toHaveBeenCalled();
    });

    it('runs the check, shows its report and keeps it in the browser for the page and language', async () => {
        let answer;
        runCrawlerCheck.mockReturnValue(new Promise(resolve => {
            answer = resolve;
        }));
        const {result} = renderCheck();
        let done;
        act(() => {
            done = result.current.run();
        });
        expect(result.current).toMatchObject({phase: 'running', runs: 1});

        await act(async () => {
            answer(REPORT);
            await done;
        });

        expect(runCrawlerCheck).toHaveBeenCalledWith({path: PATH, language: 'en'});
        expect(result.current).toMatchObject({report: REPORT, phase: 'done', runs: 1, error: null});
        expect(typeof result.current.ranAt).toBe('number');
        expect(JSON.parse(globalThis.localStorage.getItem(CACHE_KEY))).toEqual({schema: 8, timestamp: result.current.ranAt, report: REPORT});
    });

    it('restores the report kept for the page, with when it ran, and counts it as no run of the drawer', () => {
        globalThis.localStorage.setItem(CACHE_KEY, JSON.stringify({schema: 8, timestamp: 1234, report: REPORT}));
        const {result} = renderCheck();

        expect(result.current).toMatchObject({report: REPORT, ranAt: 1234, phase: 'done', runs: 0});
    });

    it('ignores a kept report of another shape, or one the browser cannot read', () => {
        globalThis.localStorage.setItem(CACHE_KEY, JSON.stringify({schema: 7, timestamp: 1234, report: REPORT}));
        expect(renderCheck().result.current.report).toBeNull();

        globalThis.localStorage.setItem(CACHE_KEY, '{broken');
        expect(renderCheck().result.current.phase).toBe('idle');
    });

    it('shows the report of the page it moves to, or none', () => {
        globalThis.localStorage.setItem(CACHE_KEY, JSON.stringify({schema: 8, timestamp: 1234, report: REPORT}));
        const {result, rerender} = renderCheck();
        rerender({path: '/sites/digitall/about', language: 'en', active: true, citationsOn: true});

        expect(result.current).toMatchObject({report: null, ranAt: null, phase: 'idle'});
    });

    it('says the crawlers are rate limited, or that the check failed', async () => {
        runCrawlerCheck.mockRejectedValueOnce(failure('rateLimit')).mockRejectedValueOnce(failure('generic'));
        const {result} = renderCheck();
        await act(() => result.current.run());
        expect(result.current).toMatchObject({error: 'geo.error.rateLimit', phase: 'idle', report: null, runs: 1});

        await act(() => result.current.run());
        expect(result.current).toMatchObject({error: 'geo.error.generic', runs: 2});
        expect(globalThis.localStorage.getItem(CACHE_KEY)).toBeNull();
    });

    it('still shows the report when the browser cannot keep it', async () => {
        vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
            throw new Error('QuotaExceededError');
        });
        runCrawlerCheck.mockResolvedValue(REPORT);
        const {result} = renderCheck();
        await act(() => result.current.run());

        expect(result.current).toMatchObject({report: REPORT, phase: 'done'});
    });
});

describe('useGeoCheck citations', () => {
    it('loads the citations of the last sync once a domain that shows them showed', async () => {
        const citations = {configured: true, citations: [{engine: 'perplexity'}]};
        fetchPageCitations.mockResolvedValue(citations);
        const {result} = renderCheck();
        expect(result.current.citationsState).toBe('loading');

        await waitFor(() => expect(result.current.citationsState).toBe('ready'));
        expect(result.current.citations).toEqual(citations);
        expect(fetchPageCitations).toHaveBeenCalledWith({path: PATH, language: 'en'});
    });

    it('reads nothing until a domain that shows them showed', () => {
        const {result} = renderCheck({active: false});

        expect(result.current.citationsState).toBe('loading');
        expect(fetchPageCitations).not.toHaveBeenCalled();
    });

    it('is off when the site does not show the citations, without asking the server', () => {
        const {result} = renderCheck({citationsOn: false});

        expect(result.current.citationsState).toBe('off');
        expect(fetchPageCitations).not.toHaveBeenCalled();
    });

    it('reads a site with no BotRank binding, or a refusal of the server, as not configured', async () => {
        fetchPageCitations.mockResolvedValueOnce({configured: false});
        const unbound = renderCheck();
        await waitFor(() => expect(unbound.result.current.citationsState).toBe('notConfigured'));

        fetchPageCitations.mockResolvedValueOnce(null);
        const empty = renderCheck();
        await waitFor(() => expect(empty.result.current.citationsState).toBe('notConfigured'));

        fetchPageCitations.mockRejectedValueOnce(failure(403));
        const refused = renderCheck();
        await waitFor(() => expect(refused.result.current.citationsState).toBe('notConfigured'));
    });

    it('reports other errors as failed', async () => {
        fetchPageCitations.mockRejectedValueOnce(failure(500));
        const {result} = renderCheck();

        await waitFor(() => expect(result.current.citationsState).toBe('failed'));
    });

    it('ignores the citations of a page the drawer left', async () => {
        let answer;
        fetchPageCitations.mockReturnValueOnce(new Promise(resolve => {
            answer = resolve;
        }));
        const later = {configured: true, citations: [{engine: 'chatgpt'}]};
        fetchPageCitations.mockResolvedValueOnce(later);
        const {result, rerender} = renderCheck();
        rerender({path: '/sites/digitall/about', language: 'en', active: true, citationsOn: true});
        await waitFor(() => expect(result.current.citationsState).toBe('ready'));
        await act(async () => answer({configured: true, citations: [{engine: 'stale'}]}));

        expect(result.current.citations).toEqual(later);
    });
});
