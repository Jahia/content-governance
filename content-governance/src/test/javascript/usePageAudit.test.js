// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {act, renderHook} from '@testing-library/react';
import {CACHE_SCHEMA, keepEnabled, usePageAudit} from '../../javascript/audit/usePageAudit.js';
import {checkPage} from '../../javascript/audit/pageCheck.js';
import {runChecks} from '../../javascript/audit/runChecks.js';
import {fetchPageAudits, fetchPageLastModified, saveAudit} from '../../javascript/audit/auditHistory.js';
import {findEditFrameDocument} from '../../javascript/audit/editFrame.js';

// The translation function keeps its identity across renders, as react-i18next's does: the time limit of the
// frame depends on it.
const i18n = vi.hoisted(() => ({
    t: (key, params) => `${key}${params ? JSON.stringify(params) : ''}`,
    i18n: {language: 'fr'}
}));
vi.mock('../../javascript/common/i18n.js', () => ({useGovernanceTranslation: () => i18n}));

// The steps that reach the server or the checks of the browser are replaced; the shaping of their results runs
// for real.
vi.mock('../../javascript/audit/rules.js', async importOriginal => {
    const actual = await importOriginal();
    return {...actual, fetchRules: vi.fn(async () => actual.ruleBook([]))};
});
vi.mock('../../javascript/audit/pageCheck.js', async importOriginal => ({...await importOriginal(), checkPage: vi.fn()}));
vi.mock('../../javascript/audit/runChecks.js', async importOriginal => ({...await importOriginal(), runChecks: vi.fn()}));
vi.mock('../../javascript/audit/auditHistory.js', async importOriginal => ({
    ...await importOriginal(),
    fetchPageAudits: vi.fn(),
    fetchPageLastModified: vi.fn(),
    saveAudit: vi.fn()
}));
vi.mock('../../javascript/audit/editFrame.js', async importOriginal => {
    const actual = await importOriginal();
    return {...actual, findEditFrameDocument: vi.fn(actual.findEditFrameDocument)};
});

const PATH = '/sites/digitall/home';
const CACHE_KEY = `content-governance:audit:en:${PATH}`;
const SETTLE_MS = 2500;
const FRAME_MOUNT_MS = 400;
const FRAME_LOAD_LIMIT_MS = 20_000;
const PAGE_LIMIT_MS = 60_000;

// `isOn` keeps its identity while the layout stays the same, as the drawer gives it
const allOn = () => true;
const withoutVitals = tab => tab !== 'vitals';
const serverOff = tab => ['vitals', 'ecodesign'].includes(tab);
// The check of the server gives the HTML rules of Accessibility too
const accessibilityOnly = tab => tab === 'accessibility';

/** What the check of the server gives a page, as `tabResults` shapes it. */
const serverResults = change => ({
    seo: {title: {text: 'Home'}, description: {text: 'Welcome'}, imagesWithoutAlt: 2, recommendations: []},
    readability: {score: 42, recommendations: []},
    links: {total: 3, recommendations: []},
    jahia: {recommendations: []},
    accessibility: [],
    ecodesign: [],
    other: {recommendations: [], views: []},
    unread: [],
    ...change
});

const BROWSER_RUN = {results: [], incomplete: {}, notChecked: []};

/** A preview frame: a parsed document and the status its navigation answered. */
function pageFrame({status = 200, html = '<main><p id="intro">Hello world of pages</p></main>'} = {}) {
    const doc = document.implementation.createHTMLDocument('page');
    doc.body.innerHTML = html;
    return {contentDocument: doc, contentWindow: {performance: {getEntriesByType: () => [{responseStatus: status}]}}};
}

const advance = async ms => {
    await act(async () => {
        await vi.advanceTimersByTimeAsync(ms);
    });
};

const renderAudit = (props = {}) => renderHook(p => usePageAudit(p), {
    initialProps: {path: PATH, language: 'en', active: true, isOn: allOn, ...props}
});

/** Mounts the frame, gives it a page and lets its load event start the analysis, then the page settle. */
async function auditPage(result, frame = pageFrame()) {
    await advance(FRAME_MOUNT_MS);
    result.current.frameRef.current = frame;
    act(() => result.current.handleFrameLoad());
    await advance(SETTLE_MS);
}

const cachedEntry = (timestamp, results) => JSON.stringify({schema: CACHE_SCHEMA, timestamp, results});
const storedPage = {title: 'Home', description: '', imagesWithoutAlt: 0, schema: CACHE_SCHEMA};
const fullResults = extra => ({page: storedPage, a11y: {}, seo: {}, vitals: {}, readability: {}, ecodesign: {}, links: {}, jahia: {}, ...extra});

beforeEach(() => {
    vi.useFakeTimers();
    globalThis.localStorage.clear();
    checkPage.mockResolvedValue(serverResults());
    runChecks.mockResolvedValue(BROWSER_RUN);
    fetchPageAudits.mockResolvedValue([]);
    fetchPageLastModified.mockResolvedValue(null);
    saveAudit.mockResolvedValue({auditedAt: '2026-12-01T10:00:00Z', auditedBy: 'mathias'});
    vi.spyOn(console, 'warn').mockImplementation(() => {});
    vi.spyOn(console, 'error').mockImplementation(() => {});
    vi.spyOn(console, 'debug').mockImplementation(() => {});
});

afterEach(() => {
    vi.useRealTimers();
    vi.clearAllMocks();
    vi.restoreAllMocks();
    delete globalThis.contextJsParameters;
});

describe('usePageAudit before the check is needed', () => {
    it('stays idle and reads nothing until a domain that reads it shows', () => {
        globalThis.contextJsParameters = {contextPath: '/jahia'};
        const {result} = renderAudit({active: false});

        expect(result.current).toMatchObject({status: 'idle', busy: false, ready: false, results: null, frameVisible: false, previewCollapsed: true});
        expect(result.current.previewUrl).toBe(`/jahia/cms/render/default/en${PATH}.html?pageAuditRun=0`);
        expect(fetchPageAudits).not.toHaveBeenCalled();
    });

    it('shows the preview beside the results outside Page Builder, and hides it behind them beside Page Builder', () => {
        const {result} = renderAudit();
        expect(result.current.previewCollapsed).toBe(false);

        findEditFrameDocument.mockReturnValueOnce(document);
        const {result: beside} = renderAudit();
        expect(beside.current.previewCollapsed).toBe(true);
    });
});

describe('usePageAudit fresh audit', () => {
    it('loads, mounts the frame after the drawer settled, analyses the page, then caches and shares a complete audit', async () => {
        const {result} = renderAudit();
        expect(result.current).toMatchObject({status: 'loading', busy: true, frameVisible: false});

        await advance(FRAME_MOUNT_MS - 1);
        expect(result.current.frameVisible).toBe(false);
        await advance(1);
        expect(result.current.frameVisible).toBe(true);

        result.current.frameRef.current = pageFrame();
        act(() => result.current.handleFrameLoad());
        expect(result.current).toMatchObject({status: 'analyzing', busy: true});
        // The page settles before it is measured: client islands hydrate, layout ends
        await advance(SETTLE_MS - 1);
        expect(runChecks).not.toHaveBeenCalled();
        await advance(1);

        expect(result.current).toMatchObject({status: 'ready', ready: true, busy: false, error: null, auditedBy: 'mathias'});
        const {results} = result.current;
        expect(results.page).toEqual({title: 'Home', description: 'Welcome', imagesWithoutAlt: 2, schema: CACHE_SCHEMA});
        expect(Object.keys(results).sort()).toEqual(['a11y', 'ecodesign', 'jahia', 'links', 'other', 'page', 'readability', 'seo', 'vitals']);
        expect(results.incomplete).toBeUndefined();
        expect(results.readability).toMatchObject({score: 42});
        expect(result.current.auditedAt).toBe(Date.now());

        // The texts of the rules follow the language of the interface, and the check reads the content language
        expect(checkPage).toHaveBeenCalledWith(null, PATH, 'en', expect.anything());
        expect(runChecks.mock.calls[0][2]).toBe('fr');

        const cached = JSON.parse(globalThis.localStorage.getItem(CACHE_KEY));
        expect(cached).toEqual({schema: CACHE_SCHEMA, timestamp: result.current.auditedAt, results});
        expect(saveAudit).toHaveBeenCalledWith(null, PATH, 'en', results);
        expect(result.current.history).toEqual([{auditedAt: '2026-12-01T10:00:00Z', auditedBy: 'mathias'}]);
    });

    it('strips the editing tooling of the preview before the checks of the browser see it', async () => {
        const frame = pageFrame({html: '<a class="tst-openPersonaPanel">Persona</a><iframe id="personas_panel"></iframe><p>Text</p>'});
        let seen = null;
        runChecks.mockImplementation(async f => {
            seen = f.contentDocument.body.innerHTML;
            return BROWSER_RUN;
        });
        const {result} = renderAudit();
        await auditPage(result, frame);

        expect(seen).toBe('<p>Text</p>');
    });

    it('keeps only the results of the views the site shows', async () => {
        const {result} = renderAudit({isOn: withoutVitals});
        await auditPage(result);

        expect(result.current.results).not.toHaveProperty('vitals');
        expect(result.current.results).toHaveProperty('seo');
    });

    it('does not run the check of the server when no view that reads it is shown, and keeps empty page facts', async () => {
        const {result} = renderAudit({isOn: serverOff});
        await auditPage(result);

        expect(checkPage).not.toHaveBeenCalled();
        expect(result.current.results.page).toEqual({title: '', description: '', imagesWithoutAlt: 0, schema: CACHE_SCHEMA});
        expect(Object.keys(result.current.results).sort()).toEqual(['ecodesign', 'page', 'vitals']);
        expect(result.current.status).toBe('ready');
    });

    it('analyses a run once, whichever of the load event and the time limit comes first, and a later load too', async () => {
        const {result} = renderAudit();
        await auditPage(result);
        act(() => result.current.handleFrameLoad());
        await advance(SETTLE_MS);

        expect(runChecks).toHaveBeenCalledTimes(1);
    });

    it('refuses to audit an error page', async () => {
        const {result} = renderAudit();
        await auditPage(result, pageFrame({status: 404}));

        expect(result.current).toMatchObject({status: 'error', error: 'HTTP 404', busy: false, ready: false});
        expect(runChecks).not.toHaveBeenCalled();
        expect(globalThis.localStorage.getItem(CACHE_KEY)).toBeNull();
    });

    it('reports a preview that is gone when the analysis starts', async () => {
        const {result} = renderAudit();
        await auditPage(result, null);

        expect(result.current).toMatchObject({status: 'error', error: 'Preview frame unavailable'});
    });

    it('keeps the audit on screen when it could not be stored for the site', async () => {
        saveAudit.mockResolvedValue(null);
        const {result} = renderAudit();
        await auditPage(result);

        expect(result.current).toMatchObject({status: 'ready', auditedBy: null, history: []});
    });
});

// No audit step can hold the drawer (.agents/README.md): a step that does not finish costs its own tabs only,
// and such a partial audit is never cached nor stored.
describe('usePageAudit steps that do not finish', () => {
    const SERVER_KEYS = ['jahia', 'links', 'other', 'readability', 'seo'];

    it('shows the other tabs when the check of the server runs out of time, and marks its tabs incomplete', async () => {
        checkPage.mockReturnValue(new Promise(() => {}));
        const {result} = renderAudit();
        await auditPage(result);
        expect(result.current.status).toBe('analyzing');

        await advance(PAGE_LIMIT_MS - 1);
        expect(result.current.status).toBe('analyzing');
        await advance(1);

        const timedOut = {incomplete: 'timedOut', seconds: 60};
        expect(result.current.status).toBe('ready');
        expect(result.current.results.incomplete).toEqual(Object.fromEntries([...SERVER_KEYS, 'page'].map(key => [key, timedOut])));
        expect(result.current.results.page).toEqual({title: '', description: '', imagesWithoutAlt: 0, schema: CACHE_SCHEMA});
        expect(result.current.results).toHaveProperty('a11y');
        expect(globalThis.localStorage.getItem(CACHE_KEY)).toBeNull();
        expect(saveAudit).not.toHaveBeenCalled();
    });

    it('reports the check of the server that failed, with its message', async () => {
        checkPage.mockRejectedValue(new Error('GraphQL error'));
        const {result} = renderAudit();
        await auditPage(result);

        expect(result.current.results.incomplete.seo).toEqual({incomplete: 'failed', message: 'GraphQL error'});
        expect(result.current.results.incomplete.page).toEqual({incomplete: 'failed', message: 'GraphQL error'});
        expect(saveAudit).not.toHaveBeenCalled();
    });

    it('marks only the incomplete tabs that the site shows, but always a check of the server that did not finish', async () => {
        checkPage.mockRejectedValue(new Error('down'));
        const {result} = renderAudit({isOn: accessibilityOnly});
        await auditPage(result);

        expect(Object.keys(result.current.results.incomplete)).toEqual(['page']);
        expect(globalThis.localStorage.getItem(CACHE_KEY)).toBeNull();
    });

    it('marks the tabs whose state of the content the server could not read', async () => {
        checkPage.mockResolvedValue(serverResults({unread: ['jahia', 'links']}));
        const {result} = renderAudit();
        await auditPage(result);

        const unread = {incomplete: 'failed', message: 'the server could not read the repository'};
        expect(result.current.results.incomplete).toEqual({jahia: unread, links: unread});
        expect(result.current.results.page.title).toBe('Home');
        expect(saveAudit).not.toHaveBeenCalled();
    });

    it('leaves out the results of a check of the browser that did not finish', async () => {
        const timedOut = {incomplete: 'timedOut', seconds: 60};
        runChecks.mockResolvedValue({...BROWSER_RUN, incomplete: {webVitals: timedOut}});
        const {result} = renderAudit();
        await auditPage(result);

        expect(result.current.results.incomplete).toEqual({vitals: timedOut});
        expect(result.current.results).not.toHaveProperty('vitals');
        expect(result.current.results).toHaveProperty('seo');
        expect(globalThis.localStorage.getItem(CACHE_KEY)).toBeNull();
    });

    it('audits a parsed page whose load event never comes, once the frame load limit passed', async () => {
        const {result} = renderAudit();
        await advance(FRAME_MOUNT_MS);
        result.current.frameRef.current = pageFrame();

        await advance(FRAME_LOAD_LIMIT_MS - 1);
        expect(result.current.status).toBe('loading');
        await advance(1);
        expect(result.current.status).toBe('analyzing');
        await advance(SETTLE_MS);

        expect(result.current.status).toBe('ready');
        expect(runChecks).toHaveBeenCalledTimes(1);
    });

    it('reports a preview that did not load at all within the frame load limit', async () => {
        const {result} = renderAudit();
        await advance(FRAME_MOUNT_MS);
        await advance(FRAME_LOAD_LIMIT_MS);

        expect(result.current).toMatchObject({status: 'error', error: 'drawer.frameTimeout{"seconds":20}', busy: false});
        expect(runChecks).not.toHaveBeenCalled();
    });

    it('reports a preview whose document is still loading at the limit', async () => {
        const {result} = renderAudit();
        await advance(FRAME_MOUNT_MS);
        result.current.frameRef.current = {contentDocument: {readyState: 'loading', body: null}};
        await advance(FRAME_LOAD_LIMIT_MS);

        expect(result.current.status).toBe('error');
    });
});

describe('usePageAudit cached and shared audits', () => {
    it('shows the cached audit of the page at once, and never measures the page again on load', async () => {
        globalThis.localStorage.setItem(CACHE_KEY, cachedEntry(1000, fullResults()));
        const {result} = renderAudit();

        expect(result.current).toMatchObject({status: 'ready', ready: true, auditedAt: 1000, auditedBy: null, stale: false});
        await auditPage(result);
        expect(runChecks).not.toHaveBeenCalled();
        expect(fetchPageLastModified).toHaveBeenCalledWith(null, PATH, 'en');
    });

    it('marks a cached audit stale when the page changed after it', async () => {
        fetchPageLastModified.mockResolvedValue(2000);
        globalThis.localStorage.setItem(CACHE_KEY, cachedEntry(1000, fullResults()));
        const {result} = renderAudit();
        await advance(0);

        expect(result.current.stale).toBe(true);
        expect(result.current.status).toBe('ready');
    });

    it('drops a cached audit of another shape of the results', async () => {
        globalThis.localStorage.setItem(CACHE_KEY, JSON.stringify({schema: CACHE_SCHEMA - 2, timestamp: 1000, results: fullResults()}));
        const {result} = renderAudit();

        expect(result.current.status).toBe('loading');
        expect(globalThis.localStorage.getItem(CACHE_KEY)).toBeNull();
    });

    it('measures again when a view shown since the audit was cached is missing from it', () => {
        const {vitals, ...withoutVitalsResults} = fullResults();
        globalThis.localStorage.setItem(CACHE_KEY, cachedEntry(1000, withoutVitalsResults));
        const {result} = renderAudit();

        expect(vitals).toEqual({});
        expect(result.current.status).toBe('loading');
    });

    it('ignores a cache that the browser cannot read', () => {
        globalThis.localStorage.setItem(CACHE_KEY, '{not json');
        const {result} = renderAudit();

        expect(result.current.status).toBe('loading');
    });

    it('shows the newest audit stored for the site when it is newer than the cache, with who ran it', async () => {
        globalThis.localStorage.setItem(CACHE_KEY, cachedEntry(1000, fullResults()));
        const shared = fullResults({seo: {shared: true}});
        const runs = [{auditedAt: '2026-12-01T10:00:00Z', auditedBy: 'irina', results: JSON.stringify(shared)}, {auditedAt: '2026-11-01T10:00:00Z', auditedBy: 'mathias'}];
        fetchPageAudits.mockResolvedValue(runs);
        const {result} = renderAudit();
        await advance(0);

        expect(result.current).toMatchObject({status: 'ready', auditedBy: 'irina', auditedAt: Date.parse('2026-12-01T10:00:00Z'), history: runs});
        expect(result.current.results.seo).toEqual({shared: true});
    });

    it('keeps the cache when the stored audit is older, and the history either way', async () => {
        const cachedAt = Date.parse('2026-12-02T10:00:00Z');
        globalThis.localStorage.setItem(CACHE_KEY, cachedEntry(cachedAt, fullResults({seo: {cached: true}})));
        const runs = [{auditedAt: '2026-12-01T10:00:00Z', auditedBy: 'irina', results: JSON.stringify(fullResults())}];
        fetchPageAudits.mockResolvedValue(runs);
        const {result} = renderAudit();
        await advance(0);

        expect(result.current).toMatchObject({auditedBy: null, auditedAt: cachedAt, history: runs});
        expect(result.current.results.seo).toEqual({cached: true});
    });

    it('measures the page when the stored audit is unreadable and nothing is cached', async () => {
        fetchPageAudits.mockResolvedValue([{auditedAt: '2026-12-01T10:00:00Z', auditedBy: 'irina', results: '{broken'}]);
        const {result} = renderAudit();
        await auditPage(result);

        expect(result.current.status).toBe('ready');
        expect(runChecks).toHaveBeenCalledTimes(1);
    });

    it('measures the page again on re-run, without the cache nor the stored audits', async () => {
        globalThis.localStorage.setItem(CACHE_KEY, cachedEntry(1000, fullResults()));
        const {result} = renderAudit();
        await advance(0);

        act(() => result.current.rerun());
        expect(result.current).toMatchObject({runId: 1, status: 'loading', results: null, auditedAt: null});
        expect(result.current.previewUrl).toMatch(/pageAuditRun=1$/);
        await auditPage(result);

        expect(fetchPageAudits).toHaveBeenCalledTimes(1);
        expect(runChecks).toHaveBeenCalledTimes(1);
        expect(result.current.status).toBe('ready');
    });

    it('does not mount the frame of a check that closed before the stored audits answered', async () => {
        let answer;
        fetchPageAudits.mockReturnValue(new Promise(resolve => {
            answer = resolve;
        }));
        const {result, rerender} = renderAudit();
        rerender({path: PATH, language: 'en', active: false, isOn: allOn});
        await act(async () => answer([]));
        await advance(FRAME_MOUNT_MS);

        expect(result.current.frameVisible).toBe(false);
        expect(result.current.history).toEqual([]);
    });
});

describe('usePageAudit cache of the browser', () => {
    const otherKey = i => `content-governance:audit:en:/sites/digitall/page-${i}`;

    it('keeps the ten most recent audits', async () => {
        for (let i = 0; i < 10; i++) {
            globalThis.localStorage.setItem(otherKey(i), cachedEntry(1000 + i, fullResults()));
        }
        const {result} = renderAudit();
        await auditPage(result);

        const keys = Object.keys(globalThis.localStorage).filter(key => key.startsWith('content-governance:audit:'));
        expect(keys).toHaveLength(10);
        expect(keys).toContain(CACHE_KEY);
        expect(keys).not.toContain(otherKey(0));
    });

    it('evicts an unreadable entry first', async () => {
        for (let i = 0; i < 9; i++) {
            globalThis.localStorage.setItem(otherKey(i), cachedEntry(1000 + i, fullResults()));
        }
        globalThis.localStorage.setItem(otherKey(9), '{broken');
        const {result} = renderAudit();
        await auditPage(result);

        const keys = Object.keys(globalThis.localStorage);
        expect(keys).not.toContain(otherKey(9));
        expect(keys).toContain(otherKey(0));
    });

    it('keeps the two most recent audits and retries once when the storage is full', async () => {
        for (let i = 0; i < 5; i++) {
            globalThis.localStorage.setItem(otherKey(i), cachedEntry(1000 + i, fullResults()));
        }
        const setItem = vi.spyOn(Storage.prototype, 'setItem').mockImplementationOnce(() => {
            throw new Error('QuotaExceededError');
        });
        const {result} = renderAudit();
        await auditPage(result);

        expect(setItem).toHaveBeenCalledTimes(2);
        expect(Object.keys(globalThis.localStorage).sort()).toEqual([CACHE_KEY, otherKey(3), otherKey(4)].sort());
    });

    it('still shows the audit when the storage refuses it twice', async () => {
        vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
            throw new Error('QuotaExceededError');
        });
        const {result} = renderAudit();
        await auditPage(result);

        expect(result.current.status).toBe('ready');
        expect(saveAudit).toHaveBeenCalledTimes(1);
    });
});

describe('usePageAudit highlight', () => {
    beforeEach(() => {
        Element.prototype.scrollIntoView = vi.fn();
    });
    afterEach(() => {
        delete Element.prototype.scrollIntoView;
    });

    const withFrame = () => {
        const hook = renderAudit({active: false});
        const frame = pageFrame({html: '<main><h1 id="title">Our offer</h1><p id="intro">Hello world of pages, read on</p></main>'});
        hook.result.current.frameRef.current = frame;
        return {...hook, doc: frame.contentDocument};
    };

    it('marks the element of a selector in the preview, and opens the preview for it', () => {
        const {result, doc} = withFrame();
        let found;
        act(() => {
            found = result.current.highlight('#intro');
        });

        const intro = doc.getElementById('intro');
        expect(found).toBe(true);
        expect(intro.style.outline).toMatch(/^3px solid/);
        expect(intro.style.outlineOffset).toBe('2px');
        expect(intro.scrollIntoView).toHaveBeenCalledWith({behavior: 'smooth', block: 'center'});
        expect(result.current.previewCollapsed).toBe(false);
    });

    it('moves the mark from one element to the next, and clears it with the drawer', () => {
        const {result, doc, unmount} = withFrame();
        act(() => {
            result.current.highlight('#intro');
        });
        act(() => {
            result.current.highlight('#title');
        });

        expect(doc.getElementById('intro').style.outline).toBe('');
        expect(doc.getElementById('title').style.outline).not.toBe('');
        unmount();
        expect(doc.getElementById('title').style.outline).toBe('');
    });

    it('answers false for a selector that is missing, invalid, or a preview with no document', () => {
        const {result} = withFrame();

        expect(result.current.highlight('#gone')).toBe(false);
        expect(result.current.highlight('[[')).toBe(false);
        result.current.frameRef.current = null;
        expect(result.current.highlight('#intro')).toBe(false);
    });

    it('marks the element of the page under edit when Page Builder shows the page', () => {
        const {result} = withFrame();
        const editDoc = document.implementation.createHTMLDocument('edit');
        editDoc.body.innerHTML = '<div id="jahia-portal-root"></div><p id="intro">Hello world of pages, read on</p>';
        findEditFrameDocument.mockReturnValueOnce(editDoc);
        act(() => {
            result.current.highlight('#intro');
        });

        expect(editDoc.getElementById('intro').style.outline).toMatch(/^3px solid/);
        // The preview stays as it was: the page under edit is already on screen
        expect(result.current.previewCollapsed).toBe(true);
    });

    it('marks the tightest element that holds some words', () => {
        const {result, doc} = withFrame();
        let found;
        act(() => {
            found = result.current.highlightText('hello  WORLD of pages');
        });

        expect(found).toBe(true);
        expect(doc.getElementById('intro').style.outline).not.toBe('');
        expect(result.current.highlightText('nowhere to be found')).toBe(false);
    });
});

describe('usePageAudit export', () => {
    it('exports nothing before an audit', () => {
        const createObjectURL = vi.fn();
        globalThis.URL.createObjectURL = createObjectURL;
        const {result} = renderAudit({active: false});
        result.current.exportJson();

        expect(createObjectURL).not.toHaveBeenCalled();
    });

    it('downloads the audit as JSON named after the page', async () => {
        let blob = null;
        globalThis.URL.createObjectURL = vi.fn(value => {
            blob = value;
            return 'blob:audit';
        });
        globalThis.URL.revokeObjectURL = vi.fn();
        const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function () {
            expect(this.download).toBe('content-governance-audit-home.json');
        });
        const {result} = renderAudit();
        await auditPage(result);
        result.current.exportJson();

        expect(click).toHaveBeenCalledTimes(1);
        expect(globalThis.URL.revokeObjectURL).toHaveBeenCalledWith('blob:audit');
        const payload = JSON.parse(await blob.text());
        expect(payload).toEqual({
            path: PATH,
            language: 'en',
            url: `/cms/render/default/en${PATH}.html`,
            auditedAt: result.current.auditedAt,
            results: result.current.results
        });
    });
});

describe('keepEnabled', () => {
    it('keeps the results of the views the site shows, and the page facts', () => {
        expect(keepEnabled(fullResults(), withoutVitals))
            .toEqual({page: storedPage, a11y: {}, seo: {}, readability: {}, ecodesign: {}, links: {}, jahia: {}});
    });

    it('accepts an audit with no results of the other subdomains, stored before they existed', () => {
        expect(keepEnabled(fullResults(), allOn)).not.toHaveProperty('other');
        expect(keepEnabled(fullResults({other: {views: []}}), allOn).other).toEqual({views: []});
    });

    it('refuses an audit that misses a view the site shows', () => {
        const {seo, ...noSeo} = fullResults();
        expect(seo).toEqual({});
        expect(keepEnabled(noSeo, allOn)).toBeNull();
        expect(keepEnabled(noSeo, tab => tab !== 'seo')).not.toBeNull();
    });

    it('marks an audit of the shape before the rules worded every finding, and refuses older shapes', () => {
        const legacy = fullResults({page: {...storedPage, schema: CACHE_SCHEMA - 1}});
        expect(keepEnabled(legacy, allOn)).toMatchObject({legacy: true});
        expect(keepEnabled(fullResults({page: {...storedPage, schema: CACHE_SCHEMA - 2}}), allOn)).toBeNull();
        expect(keepEnabled({seo: {}}, allOn)).toBeNull();
    });
});
