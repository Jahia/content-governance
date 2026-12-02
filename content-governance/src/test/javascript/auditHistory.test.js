import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {
    countsOf,
    fetchPageAudits,
    fetchPageLastModified,
    PAGE_AUDITS,
    SAVE_AUDIT,
    SAVE_FINDINGS,
    saveAudit,
    saveFindings,
    storedResults
} from '../../javascript/audit/auditHistory.js';

/** An Apollo client whose query and mutation answer `data`, or fail with `error`. */
const client = ({data, error} = {}) => {
    const answer = vi.fn(() => (error ? Promise.reject(error) : Promise.resolve({data})));
    return {query: answer, mutate: answer};
};

const RUN = {auditedAt: '2026-11-30T10:00:00Z', auditedBy: 'mathias', summary: {counts: [{tab: 'seo', count: 2}], total: 2}};

describe('the stored audits', () => {
    beforeEach(() => {
        vi.spyOn(console, 'warn').mockImplementation(() => {});
    });
    afterEach(() => vi.restoreAllMocks());

    describe('fetchPageLastModified', () => {
        it('asks for the last change of the page and its own content, never from the cache, in epoch millis', async () => {
            const apollo = client({data: {jcr: {nodeByPath: {aggregatedLastModifiedDate: '2026-11-30T10:00:00.000Z'}}}});
            await expect(fetchPageLastModified(apollo, '/sites/digitall/home', 'fr')).resolves.toBe(Date.parse('2026-11-30T10:00:00.000Z'));
            const [{query, variables, fetchPolicy}] = apollo.query.mock.calls[0];
            expect(variables).toEqual({path: '/sites/digitall/home', language: 'fr'});
            expect(fetchPolicy).toBe('no-cache');
            // The probe stops at the sub-pages: their changes do not make the audit of this page stale
            expect(query).toContain('recursionTypesFilter: {multi: NONE, types: ["jnt:page"]}');
        });

        it('answers null when the date is unknown or the probe fails, so the audit is not called stale', async () => {
            await expect(fetchPageLastModified(client({data: {jcr: {nodeByPath: null}}}), '/p', 'en')).resolves.toBeNull();
            await expect(fetchPageLastModified(client({data: null}), '/p', 'en')).resolves.toBeNull();
            await expect(fetchPageLastModified(client({error: new Error('down')}), '/p', 'en')).resolves.toBeNull();
            expect(console.warn).toHaveBeenCalledTimes(1);
        });
    });

    describe('fetchPageAudits', () => {
        it('asks the network for the runs of a tab on a page, and answers them', async () => {
            const runs = [{tab: 'audit', ...RUN, results: '{}'}];
            const apollo = client({data: {contentGovernance: {pageAudits: runs}}});
            await expect(fetchPageAudits(apollo, '/sites/digitall/home', 'en', 'geo')).resolves.toBe(runs);
            expect(apollo.query).toHaveBeenCalledWith({
                query: PAGE_AUDITS,
                variables: {path: '/sites/digitall/home', language: 'en', tab: 'geo'},
                fetchPolicy: 'network-only'
            });
        });

        it('asks for Page quality when no tab is named', async () => {
            const apollo = client({data: {contentGovernance: {pageAudits: []}}});
            await fetchPageAudits(apollo, '/p', 'en');
            expect(apollo.query.mock.calls[0][0].variables).toEqual({path: '/p', language: 'en', tab: undefined});
        });

        it('answers no run when the server gives none or fails, so the drawer works from its own cache', async () => {
            await expect(fetchPageAudits(client({data: {contentGovernance: null}}), '/p', 'en')).resolves.toEqual([]);
            await expect(fetchPageAudits(client({error: new Error('forbidden')}), '/p', 'en')).resolves.toEqual([]);
            expect(console.warn).toHaveBeenCalledWith('[content-governance] stored audits unavailable', expect.any(Error));
        });
    });

    describe('saveAudit', () => {
        it('sends the results as JSON text and answers the stored run', async () => {
            const apollo = client({data: {contentGovernance: {saveAudit: RUN}}});
            const results = {page: {title: 'Home'}, seo: {recommendations: []}};
            await expect(saveAudit(apollo, '/sites/digitall/home', 'en', results)).resolves.toBe(RUN);
            expect(apollo.mutate).toHaveBeenCalledWith({
                mutation: SAVE_AUDIT,
                variables: {path: '/sites/digitall/home', language: 'en', results: JSON.stringify(results)}
            });
        });

        it('answers null when the run could not be stored, without failing the audit', async () => {
            await expect(saveAudit(client({data: {}}), '/p', 'en', {})).resolves.toBeNull();
            await expect(saveAudit(client({error: new Error('refused')}), '/p', 'en', {})).resolves.toBeNull();
            expect(console.warn).toHaveBeenCalledWith('[content-governance] the audit could not be stored', expect.any(Error));
        });
    });

    describe('saveFindings', () => {
        it('sends the findings of a tab as JSON text and answers the stored run', async () => {
            const stored = {tab: 'geo', ...RUN};
            const apollo = client({data: {contentGovernance: {saveFindings: stored}}});
            const findings = [{key: 'geo.faq', severity: 'moderate', title: 'No FAQ'}];
            await expect(saveFindings(apollo, '/p', 'de', 'geo', findings)).resolves.toBe(stored);
            expect(apollo.mutate).toHaveBeenCalledWith({
                mutation: SAVE_FINDINGS,
                variables: {path: '/p', language: 'de', tab: 'geo', findings: JSON.stringify(findings)}
            });
        });

        it('answers null when the findings could not be stored, and names the tab in the console', async () => {
            await expect(saveFindings(client({data: null}), '/p', 'en', 'geo', [])).resolves.toBeNull();
            await expect(saveFindings(client({error: new Error('refused')}), '/p', 'en', 'compliance', [])).resolves.toBeNull();
            expect(console.warn).toHaveBeenCalledWith('[content-governance] the findings of "compliance" could not be stored', expect.any(Error));
        });
    });
});

describe('countsOf', () => {
    it('gives the issues of each tab a run measured', () => {
        expect(countsOf({counts: [{tab: 'seo', count: 2}, {tab: 'links', count: 0}], total: 2})).toEqual({seo: 2, links: 0});
    });

    it('gives no count for a run with no summary', () => {
        expect(countsOf(null)).toEqual({});
        expect(countsOf({total: 0})).toEqual({});
    });
});

describe('storedResults', () => {
    it('reads the results of a stored run', () => {
        expect(storedResults({results: '{"page":{"schema":7}}'})).toEqual({page: {schema: 7}});
    });

    it('answers null for no run, a run without results, or results that do not parse', () => {
        expect(storedResults(null)).toBeNull();
        expect(storedResults({auditedAt: 'x'})).toBeNull();
        expect(storedResults({results: ''})).toBeNull();
        expect(storedResults({results: '{not json'})).toBeNull();
    });
});
