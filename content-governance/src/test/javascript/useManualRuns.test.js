// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {act, renderHook, waitFor} from '@testing-library/react';
import {useManualRuns} from '../../javascript/audit/useManualRuns.js';
import {runChecks} from '../../javascript/audit/runChecks.js';
import {MANUAL_RUNS, RUN_MANUAL_RULES} from '../../javascript/audit/manualRuns.js';
import {ruleBook} from '../../javascript/audit/rules.js';

const apollo = vi.hoisted(() => ({client: null}));
vi.mock('@apollo/client', async importOriginal => ({...await importOriginal(), useApolloClient: () => apollo.client}));
vi.mock('../../javascript/audit/runChecks.js', async importOriginal => ({...await importOriginal(), runChecks: vi.fn()}));

const PATH = '/sites/digitall/home';
const AT = '2026-12-01T10:00:00Z';
const RESULTS = [{ruleId: 'seo.tone', passed: false, values: {}, findings: []}];

/** A run as the API answers it, its results in JSON. */
const apiRun = (by = 'irina', results = RESULTS) => ({auditedAt: AT, auditedBy: by, results: JSON.stringify({results})});
const parsed = (by = 'irina', results = RESULTS) => ({at: Date.parse(AT), by, results});

const RULES = ruleBook([
    {id: 'seo.tone', subdomain: 'seo', trigger: 'manual'},
    {id: 'seo.altText', subdomain: 'seo', trigger: 'manual', runtime: 'browser', evaluator: 'model'},
    {id: 'seo.offRule', subdomain: 'seo', trigger: 'manual', runtime: 'browser', evaluator: 'model', enabled: false},
    {id: 'seo.auto', subdomain: 'seo', runtime: 'browser', evaluator: 'model'},
    {id: 'a11y.manual', subdomain: 'accessibility', trigger: 'manual', runtime: 'browser', evaluator: 'model'}
]);

const frameRef = {current: {contentDocument: {}, contentWindow: {}}};
const noFrame = {current: null};

const renderRuns = (props = {}) => renderHook(p => useManualRuns(p), {
    initialProps: {path: PATH, language: 'en', subdomains: ['seo', 'links'], rules: RULES, frameRef, uiLanguage: 'fr', ...props}
});

beforeEach(() => {
    apollo.client = {
        query: vi.fn(async ({variables}) => ({data: {contentGovernance: {manualRuns: variables.subdomain === 'seo' ? [apiRun()] : []}}})),
        mutate: vi.fn(async () => ({data: {contentGovernance: {runManualRules: apiRun('mathias')}}}))
    };
    runChecks.mockResolvedValue({results: [{ruleId: 'seo.altText', passed: true}], incomplete: {}, notChecked: []});
    vi.spyOn(console, 'warn').mockImplementation(() => {});
});

afterEach(() => {
    vi.clearAllMocks();
    vi.restoreAllMocks();
});

describe('useManualRuns stored runs', () => {
    it('reads the last run stored for each subdomain that holds a rule on demand', async () => {
        const {result} = renderRuns();
        expect(result.current.of('seo')).toEqual({status: 'loading', run: null, error: null});

        await waitFor(() => expect(result.current.of('seo').status).toBe('ready'));
        expect(result.current.of('seo')).toEqual({status: 'ready', run: parsed(), error: null});
        expect(result.current.of('links')).toEqual({status: 'ready', run: null, error: null});
        expect(apollo.client.query).toHaveBeenCalledWith({query: MANUAL_RUNS, variables: {path: PATH, language: 'en', subdomain: 'seo'}, fetchPolicy: 'no-cache'});
        expect(result.current.subdomains).toEqual(['seo', 'links']);
    });

    it('answers loading for a subdomain it does not know', () => {
        const {result} = renderRuns();

        expect(result.current.of('readability')).toEqual({status: 'loading', run: null, error: null});
    });

    it('reads nothing with no subdomain, or no client', () => {
        renderRuns({subdomains: []});
        expect(apollo.client.query).not.toHaveBeenCalled();

        const {query} = apollo.client;
        apollo.client = null;
        renderRuns();
        expect(query).not.toHaveBeenCalled();
    });

    it('keeps the error of a subdomain whose runs cannot be read, and reads the others', async () => {
        apollo.client.query.mockImplementation(async ({variables}) => {
            if (variables.subdomain === 'seo') {
                throw new Error('Forbidden');
            }
            return {data: {contentGovernance: {manualRuns: [apiRun()]}}};
        });
        const {result} = renderRuns();

        await waitFor(() => expect(result.current.of('seo')).toMatchObject({status: 'error', error: 'Forbidden'}));
        await waitFor(() => expect(result.current.of('links')).toMatchObject({status: 'ready', run: parsed()}));
    });

    it('ignores the answers for a page the drawer left', async () => {
        const answers = [];
        apollo.client.query.mockImplementation(() => new Promise(resolve => {
            answers.push(resolve);
        }));
        const {result, rerender} = renderRuns({subdomains: ['seo']});
        rerender({path: '/sites/digitall/about', language: 'en', subdomains: ['seo'], rules: RULES, frameRef, uiLanguage: 'fr'});
        await act(async () => answers[0]({data: {contentGovernance: {manualRuns: [apiRun('stale')]}}}));

        expect(result.current.of('seo').status).toBe('loading');
        await act(async () => answers[1]({data: {contentGovernance: {manualRuns: [apiRun()]}}}));
        expect(result.current.of('seo').run).toEqual(parsed());
    });
});

describe('useManualRuns run on demand', () => {
    it('runs the rules of the browser of the subdomain on the preview, then every rule of it on the server', async () => {
        const {result} = renderRuns();
        await waitFor(() => expect(result.current.of('seo').status).toBe('ready'));
        let done;
        act(() => {
            done = result.current.run('seo');
        });
        expect(result.current.of('seo')).toMatchObject({status: 'running', error: null});
        await act(() => done);

        // Only the rules on demand of the subdomain that are on and run in the browser
        const [frame, given, language, checks, options] = runChecks.mock.calls[0];
        expect(frame).toBe(frameRef.current);
        expect(given.all().map(rule => rule.id)).toEqual(['seo.altText']);
        expect([language, checks, options]).toEqual(['fr', undefined, {manual: true}]);
        expect(apollo.client.mutate).toHaveBeenCalledWith({
            mutation: RUN_MANUAL_RULES,
            variables: {path: PATH, language: 'en', subdomain: 'seo', browserResults: JSON.stringify([{ruleId: 'seo.altText', passed: true}])}
        });
        expect(result.current.of('seo')).toEqual({status: 'ready', run: parsed('mathias'), error: null});
    });

    it('runs a subdomain with no rule of the browser on the server only, without the preview', async () => {
        const {result} = renderRuns({frameRef: noFrame});
        await act(() => result.current.run('links'));

        expect(runChecks).not.toHaveBeenCalled();
        expect(apollo.client.mutate.mock.calls[0][0].variables.browserResults).toBeNull();
        expect(result.current.of('links').status).toBe('ready');
    });

    it('runs on the server only before the rules of the site are read', async () => {
        const {result} = renderRuns({rules: null});
        await act(() => result.current.run('seo'));

        expect(runChecks).not.toHaveBeenCalled();
        expect(result.current.of('seo').status).toBe('ready');
    });

    it('refuses to run the rules of the browser before the preview loaded', async () => {
        const {result} = renderRuns({frameRef: noFrame});
        await waitFor(() => expect(result.current.of('seo').status).toBe('ready'));
        await act(() => result.current.run('seo'));

        expect(apollo.client.mutate).not.toHaveBeenCalled();
        expect(result.current.of('seo')).toMatchObject({status: 'error', error: 'The preview of the page is not loaded yet'});
    });

    it('keeps the error of a run the server refused, and the run shown before', async () => {
        apollo.client.mutate.mockRejectedValue(new Error('Too many requests'));
        const {result} = renderRuns();
        await waitFor(() => expect(result.current.of('seo').status).toBe('ready'));
        await act(() => result.current.run('seo'));

        expect(result.current.of('seo')).toEqual({status: 'error', run: parsed(), error: 'Too many requests'});
    });

    it('shows no run when the stored run cannot be read', async () => {
        apollo.client.mutate.mockResolvedValue({data: {contentGovernance: {runManualRules: {auditedAt: AT, results: '{broken'}}}});
        const {result} = renderRuns();
        await act(() => result.current.run('links'));

        expect(result.current.of('links')).toMatchObject({status: 'ready', run: null});
    });
});
