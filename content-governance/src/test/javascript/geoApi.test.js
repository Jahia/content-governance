import {afterAll, afterEach, describe, expect, it, vi} from 'vitest';

const answer = vi.fn();
vi.mock('../../javascript/common/guardedFetch.js', () => ({guardedFetch: (...args) => answer(...args)}));

// Jahia served under a path: every address of the GEO servlets carries it. Some modules read it once
// when they load, so it is set before they are imported.
vi.stubGlobal('contextJsParameters', {contextPath: '/jahia'});

const citations = await import('../../javascript/geo/api/citations.js');
const crawlerCheck = await import('../../javascript/geo/api/crawlerCheck.js');
const geoReport = await import('../../javascript/geo/api/geoReport.js');
const siteFiles = await import('../../javascript/geo/api/siteFiles.js');
const siteScan = await import('../../javascript/geo/api/siteScan.js');
const siteScore = await import('../../javascript/geo/api/siteScore.js');

const json = (status, body) => ({ok: status < 400, status, json: async () => body});
const notJson = status => ({ok: status < 400, status, json: async () => {
    throw new SyntaxError('not JSON');
}});

const where = {path: '/sites/digitall/home', language: 'fr'};
const POST_HEADERS = {'Content-Type': 'application/json', 'X-Requested-With': 'XMLHttpRequest'};

/** The address and the request of the one call that the client sent, with its body parsed. */
const sent = () => {
    expect(answer).toHaveBeenCalledTimes(1);
    const [url, init] = answer.mock.calls[0];
    return {url, init, body: init.body ? JSON.parse(init.body) : undefined};
};

afterEach(() => answer.mockReset());
afterAll(() => vi.unstubAllGlobals());

describe('the client of the citations', () => {
    it('reads what the last sync stored for a page with a GET, never a POST that would reach BotRank', async () => {
        answer.mockResolvedValue(json(200, {citations: 3}));

        await expect(citations.fetchPageCitations(where)).resolves.toEqual({citations: 3});

        const {url, init} = sent();
        expect(url).toBe('/jahia/modules/content-governance/geo/citations?path=%2Fsites%2Fdigitall%2Fhome&language=fr');
        expect(init).toEqual({credentials: 'same-origin', headers: {'X-Requested-With': 'XMLHttpRequest'}});
    });

    it('asks for the whole site with the scope site', async () => {
        answer.mockResolvedValue(json(200, {pages: []}));

        await expect(citations.fetchSiteCitations(where)).resolves.toEqual({pages: []});

        expect(sent().url).toBe('/jahia/modules/content-governance/geo/citations?scope=site&path=%2Fsites%2Fdigitall%2Fhome&language=fr');
    });

    it('sends a settings action in a JSON body, with its payload beside the action', async () => {
        answer.mockResolvedValue(json(200, {saved: true}));

        await expect(citations.citationSettings('map', {projectId: 'p1', path: '/sites/digitall'})).resolves.toEqual({saved: true});

        const {url, init, body} = sent();
        expect(url).toBe('/jahia/modules/content-governance/geo/citations');
        expect(init).toMatchObject({method: 'POST', credentials: 'same-origin', headers: POST_HEADERS});
        expect(body).toEqual({action: 'map', projectId: 'p1', path: '/sites/digitall'});
    });

    it('throws the error and the type the servlet answers, with the status as its code', async () => {
        answer.mockResolvedValue(json(403, {error: 'notAllowed', type: 'access'}));

        await expect(citations.fetchPageCitations(where)).rejects.toMatchObject({message: 'notAllowed', code: 403, type: 'access'});
        await expect(citations.fetchSiteCitations(where)).rejects.toMatchObject({message: 'notAllowed', code: 403, type: 'access'});
        await expect(citations.citationSettings('status')).rejects.toMatchObject({message: 'notAllowed', code: 403, type: 'access'});
    });

    it('names the error after the citations when the answer is not JSON, such as a proxy page', async () => {
        answer.mockResolvedValue(notJson(502));

        const error = await citations.fetchPageCitations(where).catch(e => e);

        expect(error).toMatchObject({message: 'citations', code: 502});
        expect(error.type).toBeNull();
    });

    it('answers null for a success whose body is not JSON', async () => {
        answer.mockResolvedValue(notJson(200));

        await expect(citations.citationSettings('syncNow')).resolves.toBeNull();
    });

    it('lets a network failure through to the caller', async () => {
        answer.mockRejectedValue(new TypeError('Failed to fetch'));

        await expect(citations.fetchSiteCitations(where)).rejects.toThrow('Failed to fetch');
    });
});

describe('the client of the crawler check', () => {
    it('posts the page and its language, and answers what the server found', async () => {
        answer.mockResolvedValue(json(200, {crawlers: [{name: 'GPTBot', allowed: true}]}));

        await expect(crawlerCheck.runCrawlerCheck(where)).resolves.toEqual({crawlers: [{name: 'GPTBot', allowed: true}]});

        const {url, init, body} = sent();
        expect(url).toBe('/jahia/modules/content-governance/geo/crawler-check');
        expect(init).toMatchObject({method: 'POST', credentials: 'same-origin', headers: POST_HEADERS});
        expect(body).toEqual({path: '/sites/digitall/home', language: 'fr'});
    });

    it('tells the rate limit apart from any other failure, so the drawer can say to wait', async () => {
        answer.mockResolvedValue(json(429, {}));
        await expect(crawlerCheck.runCrawlerCheck(where)).rejects.toMatchObject({message: 'rateLimit', code: 'rateLimit'});

        answer.mockResolvedValue(json(500, {error: 'boom'}));
        await expect(crawlerCheck.runCrawlerCheck(where)).rejects.toMatchObject({message: 'generic', code: 'generic'});
    });

    it('asks for the crawlers with the site and language in the query, since the server checks the caller there', async () => {
        answer.mockResolvedValue(json(200, {enabled: true, agents: ['GPTBot']}));

        await expect(crawlerCheck.getStatus({path: '/sites/my site', language: 'zh_CN'})).resolves.toEqual({enabled: true, agents: ['GPTBot']});

        const {url, init} = sent();
        expect(url).toBe('/jahia/modules/content-governance/geo/crawler-check?path=%2Fsites%2Fmy%20site&language=zh_CN');
        expect(init).toEqual({credentials: 'same-origin'});
    });

    it('reads a refusal or a network failure as switched off, never as an error', async () => {
        answer.mockResolvedValue(json(403, {error: 'forbidden'}));
        await expect(crawlerCheck.getStatus(where)).resolves.toEqual({enabled: false});

        answer.mockRejectedValue(new TypeError('Failed to fetch'));
        await expect(crawlerCheck.getStatus(where)).resolves.toEqual({enabled: false});
    });
});

describe('the client of the GEO report', () => {
    it('asks whether a writer answers with a GET that names the site and the language', async () => {
        answer.mockResolvedValue(json(200, {enabled: true, provider: 'openai', model: 'gpt'}));

        await expect(geoReport.fetchReportStatus(where)).resolves.toEqual({enabled: true, provider: 'openai', model: 'gpt'});

        const {url, init} = sent();
        expect(url).toBe('/jahia/modules/content-governance/geo/report?path=%2Fsites%2Fdigitall%2Fhome&language=fr');
        expect(init).toEqual({credentials: 'same-origin'});
    });

    it('reads the stored report with the action read', async () => {
        answer.mockResolvedValue(json(200, {report: null}));

        await expect(geoReport.readReport(where)).resolves.toEqual({report: null});

        const {url, init, body} = sent();
        expect(url).toBe('/jahia/modules/content-governance/geo/report');
        expect(init).toMatchObject({method: 'POST', credentials: 'same-origin', headers: POST_HEADERS});
        expect(body).toEqual({action: 'read', path: '/sites/digitall/home', language: 'fr'});
    });

    it('asks for a report in the language the editor chose, which may differ from the content', async () => {
        answer.mockResolvedValue(json(200, {report: {summary: 'ok'}}));

        await geoReport.generateReport({...where, reportLanguage: 'de'});

        expect(sent().body).toEqual({action: 'generate', path: '/sites/digitall/home', language: 'fr', reportLanguage: 'de'});
    });

    it('names the error of a failed post after the error of the servlet, or after the report without one', async () => {
        answer.mockResolvedValue(json(503, {error: 'notConfigured'}));
        await expect(geoReport.readReport(where)).rejects.toMatchObject({message: 'notConfigured', code: 503});

        answer.mockResolvedValue(json(500, {}));
        await expect(geoReport.readReport(where)).rejects.toMatchObject({message: 'report', code: 500});

        answer.mockResolvedValue(notJson(504));
        await expect(geoReport.generateReport({...where, reportLanguage: 'en'})).rejects.toMatchObject({message: 'report', code: 504});
    });

    it('names a failed status request after the report, whatever the servlet said', async () => {
        answer.mockResolvedValue(json(400, {error: 'path required'}));

        await expect(geoReport.fetchReportStatus(where)).rejects.toMatchObject({message: 'report', code: 400});
    });
});

describe('the client of the site files', () => {
    it.each([
        ['readLlms', () => siteFiles.readLlms(where), {action: 'readLlms', path: '/sites/digitall/home', language: 'fr'}],
        ['previewRobots', () => siteFiles.previewRobots({...where, decisions: {GPTBot: 'allow'}}),
            {action: 'previewRobots', path: '/sites/digitall/home', language: 'fr', decisions: {GPTBot: 'allow'}}],
        ['applyRobots', () => siteFiles.applyRobots({...where, content: 'User-agent: *\nDisallow:'}),
            {action: 'applyRobots', path: '/sites/digitall/home', language: 'fr', content: 'User-agent: *\nDisallow:'}]
    ])('posts the action %s with exactly what it was given', async (name, call, expected) => {
        answer.mockResolvedValue(json(200, {current: 'a', proposed: 'b'}));

        await expect(call()).resolves.toEqual({current: 'a', proposed: 'b'});

        const {url, init, body} = sent();
        expect(url).toBe('/jahia/modules/content-governance/geo/site-files');
        expect(init).toMatchObject({method: 'POST', credentials: 'same-origin', headers: POST_HEADERS});
        expect(body).toEqual(expected);
    });

    it('throws the status of a failure, and never reads its body', async () => {
        const failure = {ok: false, status: 409, json: vi.fn()};
        answer.mockResolvedValue(failure);

        await expect(siteFiles.applyRobots({...where, content: ''})).rejects.toMatchObject({message: 'siteFiles', code: 409});
        expect(failure.json).not.toHaveBeenCalled();
    });
});

describe('the client of the guest visibility scan', () => {
    it('posts the action guestVisibility to the site scan servlet', async () => {
        answer.mockResolvedValue(json(200, {pages: [], hidden: 0}));

        await expect(siteScan.guestVisibility(where)).resolves.toEqual({pages: [], hidden: 0});

        const {url, init, body} = sent();
        expect(url).toBe('/jahia/modules/content-governance/geo/site-scan');
        expect(init).toMatchObject({method: 'POST', credentials: 'same-origin', headers: POST_HEADERS});
        expect(body).toEqual({action: 'guestVisibility', path: '/sites/digitall/home', language: 'fr'});
    });

    it('throws the status of a failure', async () => {
        answer.mockResolvedValue(json(429, {error: 'busy'}));

        await expect(siteScan.guestVisibility(where)).rejects.toMatchObject({message: 'siteScan', code: 429});
    });
});

describe('the client of the site score', () => {
    const base = {path: '/sites/digitall/home', language: 'fr'};

    it.each([
        ['scanStatus', () => siteScore.scanStatus(where), {action: 'scanStatus', ...base}],
        ['runScan', () => siteScore.runScan({...where, scope: 'site'}), {action: 'runScan', ...base, scope: 'site'}],
        ['sitemap', () => siteScore.checkSitemap(where), {action: 'sitemap', ...base}],
        ['freshness', () => siteScore.checkFreshness({...where, staleDays: 180}), {action: 'freshness', ...base, staleDays: 180}],
        ['languages', () => siteScore.checkLanguages(where), {action: 'languages', ...base}],
        ['schema', () => siteScore.checkSchema(where), {action: 'schema', ...base}],
        ['saveSchemaMap', () => siteScore.saveSchemaMap({...where, map: {'jnt:news': 'NewsArticle'}}),
            {action: 'saveSchemaMap', ...base, map: {'jnt:news': 'NewsArticle'}}],
        ['saveSchedule', () => siteScore.saveSchedule({...where, cron: '0 0 3 * * ?', enabled: true, scope: 'site'}),
            {action: 'saveSchedule', ...base, cron: '0 0 3 * * ?', enabled: true, scope: 'site'}]
    ])('posts the action %s to the site scan servlet', async (name, call, expected) => {
        answer.mockResolvedValue(json(200, {ok: name}));

        await expect(call()).resolves.toEqual({ok: name});

        const {url, init, body} = sent();
        expect(url).toBe('/jahia/modules/content-governance/geo/site-scan');
        expect(init).toMatchObject({method: 'POST', credentials: 'same-origin', headers: POST_HEADERS});
        expect(body).toEqual(expected);
    });

    it('leaves out of the body a field the caller did not give', async () => {
        answer.mockResolvedValue(json(200, {}));

        await siteScore.checkFreshness(where);

        expect(sent().init.body).toBe('{"action":"freshness","path":"/sites/digitall/home","language":"fr"}');
    });

    it('throws the status of a failure', async () => {
        answer.mockResolvedValue(json(503, {error: 'scanRunning'}));

        await expect(siteScore.runScan({...where, scope: 'site'})).rejects.toMatchObject({message: 'siteScore', code: 503});
    });
});
