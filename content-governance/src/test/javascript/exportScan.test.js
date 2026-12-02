import {afterEach, describe, expect, it, vi} from 'vitest';

const files = vi.hoisted(() => ({downloadCsv: vi.fn(), downloadJson: vi.fn()}));
vi.mock('../../javascript/common/exportFile.js', () => files);

const {exportCsv, exportJson, scanRows} = await import('../../javascript/geo/dashboard/exportScan.js');

const t = (key, params) => (params ? `${key} ${JSON.stringify(params)}` : key);

const run = {
    startedAt: '2026-11-30T23:58:00Z',
    finishedAt: '2026-12-01T00:04:00Z',
    aggregate: {severities: {noTitle: 'serious'}, rules: {noTitle: 'seo.title'}},
    failures: [
        {title: 'Home', path: '/sites/digitall/home', template: 'home', failed: ['noTitle', 'legacyCheck']}
    ]
};

describe('scanRows', () => {
    it('names a failed check by the id of its rule, and keeps the name of a check stored before the catalog', () => {
        expect(scanRows({run}, t)).toEqual([
            ['score', 'seo.title', 'score.check.noTitle.label', 'serious', 'Home', '/sites/digitall/home', '', 'home'],
            ['score', 'legacyCheck', 'score.check.legacyCheck.label', undefined, 'Home', '/sites/digitall/home', '', 'home']
        ]);
    });

    it('gives one row per finding of each group of the sitemap, the links and the addresses, in the order of the tabs', () => {
        const scan = {
            sitemap: {
                missing: [{title: 'News', jcrPath: '/sites/digitall/news', path: '/news.html', detail: 'not listed'}],
                redirects: [{title: 'Old', jcrPath: '/sites/digitall/old', loc: 'https://x/old', detail: '301'}]
            },
            links: {orphans: [{title: 'Lost', jcrPath: '/sites/digitall/lost', path: '/lost.html', why: 'noInbound'}],
                weak: [{title: 'Weak', jcrPath: '/sites/digitall/weak', path: '/weak.html'}]},
            vanity: {
                duplicates: [{title: 'A', jcrPath: '/sites/digitall/a', url: '/a', why: 'shared', detail: 'also /b'}],
                canonical: [{title: 'B', jcrPath: '/sites/digitall/b', url: '/b', language: 'fr'}]
            }
        };
        expect(scanRows(scan, t)).toEqual([
            ['sitemap', 'redirects', 'sitemap.kind.redirects', '', 'Old', '/sites/digitall/old', 'https://x/old', '301'],
            ['sitemap', 'missing', 'sitemap.kind.missing', '', 'News', '/sites/digitall/news', '/news.html', 'not listed'],
            ['links', 'orphans', 'links.kind.orphans', '', 'Lost', '/sites/digitall/lost', '/lost.html', 'links.why.noInbound'],
            ['links', 'weak', 'links.kind.weak', '', 'Weak', '/sites/digitall/weak', '/weak.html', ''],
            ['addresses', 'duplicates', 'vanity.kind.duplicates', '', 'A', '/sites/digitall/a', '/a', 'vanity.tag.shared · also /b'],
            ['addresses', 'canonical', 'vanity.kind.canonical', '', 'B', '/sites/digitall/b', '/b', 'fr']
        ]);
    });

    it('lists the stale entries of llms.txt and the stale content, and leaves fresh content out', () => {
        const scan = {
            llms: {stale: [{why: 'unpublished', title: 'Gone', path: '/gone.html'}]},
            freshness: {staleDays: 180, items: [
                {stale: true, title: 'Old', jcrPath: '/sites/digitall/old', path: '/old.html', modifiedOn: '2025-01-01'},
                {stale: false, title: 'New', jcrPath: '/sites/digitall/new', path: '/new.html', modifiedOn: '2026-11-01'}
            ]}
        };
        expect(scanRows(scan, t)).toEqual([
            ['llms', 'unpublished', 'files.llms.stale.title', '', 'Gone', '', '/gone.html', 'files.llms.stale.why.unpublished'],
            ['freshness', 'stale', 'export.freshnessStale {"days":180}', '', 'Old', '/sites/digitall/old', '/old.html', '2025-01-01']
        ]);
    });

    it('gives no row for a scan that holds nothing yet', () => {
        expect(scanRows({}, t)).toEqual([]);
    });
});

describe('the exports of the scan', () => {
    afterEach(() => {
        vi.useRealTimers();
        files.downloadCsv.mockReset();
        files.downloadJson.mockReset();
    });

    it('names the CSV after the site, the language and the day the scan finished, with codes that stay the same in every language', () => {
        exportCsv('digitall', {language: 'fr', run}, t);

        const [columns, rows, name] = files.downloadCsv.mock.calls[0];
        expect(columns).toEqual(['area', 'finding', 'findingLabel', 'severity', 'title', 'jcrPath', 'url', 'detail']);
        expect(rows).toHaveLength(2);
        expect(name).toBe('geo-readiness-digitall-fr-2026-12-01.csv');
    });

    it('dates the JSON with the end of the scan, else its start, else now', () => {
        exportJson('digitall', {language: 'en', run, score: 80});
        expect(files.downloadJson).toHaveBeenLastCalledWith(
            {siteKey: 'digitall', producedAt: '2026-12-01T00:04:00Z', language: 'en', run, score: 80},
            'geo-readiness-digitall-en-2026-12-01.json'
        );

        exportJson('digitall', {language: 'en', run: {startedAt: '2026-11-30T23:58:00Z'}});
        expect(files.downloadJson.mock.lastCall[1]).toBe('geo-readiness-digitall-en-2026-11-30.json');

        vi.useFakeTimers({now: new Date('2026-12-02T10:00:00Z')});
        exportJson('digitall', {language: 'en'});
        expect(files.downloadJson.mock.lastCall).toEqual([
            {siteKey: 'digitall', producedAt: '2026-12-02T10:00:00.000Z', language: 'en'},
            'geo-readiness-digitall-en-2026-12-02.json'
        ]);
    });
});
