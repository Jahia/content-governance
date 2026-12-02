// @vitest-environment jsdom
import {afterEach, describe, expect, it, vi} from 'vitest';
import {downloadText, reportFilename, reportToMarkdown} from '../../javascript/geo/util/exportReport.js';

const t = (key, params) => (params ? `${key} ${JSON.stringify(params)}` : key);

/** The lines of the Markdown after its front matter, which exportReport.test.js covers. */
const body = report => {
    const lines = reportToMarkdown(report, {site: 'Digitall', t}).split('\n');
    return lines.slice(lines.indexOf('---', 1) + 1);
};

const full = {
    generatedAt: '2026-11-10T14:03:07.512Z',
    provider: 'openai',
    model: 'gpt-5',
    verdict: 'ready',
    summary: 'Mostly ready.',
    compliance: [
        {area: 'links', status: 'fail', note: 'Two | broken\r\n  links'},
        {area: 'reachability', status: 'pass', note: null},
        {area: 'unknown', status: 'pass', note: 'dropped'}
    ],
    priorities: [{
        title: 'Fix the links', severity: 'serious', area: 'links', owner: 'editor', effort: 'low',
        why: 'Crawlers stop there.', how: '', pages: ['/sites/digitall/home']
    }],
    quickWins: ['Add a sitemap'],
    roadmap: {now: ['Fix links'], next: [], later: ['Translate']}
};

describe('reportToMarkdown, the body', () => {
    it('titles the report with the site, then the date in UTC, the model and the verdict', () => {
        expect(body(full).slice(0, 4)).toEqual([
            '',
            '# report.export.title {"site":"Digitall"}',
            '',
            'report.export.generated {"date":"2026-11-10 14:03:07 UTC"} · openai · gpt-5 · report.verdict.ready'
        ]);
    });

    it('reads a report with no verdict as partial, and names no model it does not know', () => {
        expect(body({generatedAt: '2026-11-10T14:03:07.100Z', provider: 'openai'})[3])
            .toBe('report.export.generated {"date":"2026-11-10 14:03:07 UTC"} · report.verdict.partial');
    });

    it('lists the areas in their fixed order, leaves out an area it does not know, and keeps every note on one cell', () => {
        const lines = body(full);
        const table = lines.slice(lines.indexOf('## report.compliance'));
        expect(table.slice(0, 7)).toEqual([
            '## report.compliance',
            '',
            '| report.export.area | report.export.status | report.export.note |',
            '|---|---|---|',
            '| report.area.reachability | report.status.pass |  |',
            String.raw`| report.area.links | report.status.fail | Two \| broken links |`,
            ''
        ]);
    });

    it('writes each priority with its facts, its reasons and its pages, and leaves out an empty text', () => {
        const lines = body(full);
        const start = lines.indexOf('## report.priorities');
        expect(lines.slice(start, start + 11)).toEqual([
            '## report.priorities',
            '',
            '### 1. Fix the links',
            '',
            '**score.severity.serious** · report.area.links · report.export.owner {"owner":"report.owner.editor"} · '
                + 'report.export.effort {"effort":"report.effort.low"}',
            '',
            '**report.why** Crawlers stop there.',
            '',
            '**report.pages**',
            '- `/sites/digitall/home`',
            ''
        ]);
    });

    it('lists the quick wins, and only the phases of the roadmap that hold something', () => {
        const markdown = reportToMarkdown(full, {site: 'Digitall', t});
        expect(markdown).toContain('## report.quickWins\n\n- Add a sitemap\n');
        expect(markdown).toContain('## report.roadmap\n\n### report.phase.now\n\n- Fix links\n\n### report.phase.later\n\n- Translate\n');
        expect(markdown).not.toContain('report.phase.next');
    });

    it('ends with the disclaimer, and leaves out every section the report does not carry', () => {
        const lines = body({generatedAt: '2026-11-10T14:03:07.512Z', roadmap: {now: []}});
        expect(lines.filter(line => line.startsWith('## '))).toEqual([]);
        expect(lines.slice(-4)).toEqual(['---', '', '_report.disclaimer_', '']);
    });
});

describe('reportFilename', () => {
    afterEach(() => vi.useRealTimers());

    it('names the file after the site, the language and the day of the report, so a folder sorts', () => {
        expect(reportFilename('digitall', 'fr', full, 'md')).toBe('geo-report-digitall-fr-2026-11-10.md');
    });

    it('dates a report with no date with today', () => {
        vi.useFakeTimers({now: new Date('2026-12-02T08:00:00Z')});
        expect(reportFilename('digitall', 'en', {}, 'json')).toBe('geo-report-digitall-en-2026-12-02.json');
    });
});

describe('downloadText', () => {
    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
    });

    it('hands the browser a UTF-8 file through a link that leaves the page, and frees it a second later', async () => {
        vi.useFakeTimers();
        vi.stubGlobal('URL', Object.assign(URL, {createObjectURL: vi.fn(() => 'blob:jahia/2'), revokeObjectURL: vi.fn()}));
        const clicked = [];
        vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function click() {
            clicked.push({href: this.href, download: this.download, rel: this.rel, inPage: document.body.contains(this)});
        });

        downloadText('report.md', '# Report', 'text/markdown');

        expect(clicked).toEqual([{href: 'blob:jahia/2', download: 'report.md', rel: 'noopener', inPage: true}]);
        expect(document.querySelectorAll('a')).toHaveLength(0);
        const blob = URL.createObjectURL.mock.calls[0][0];
        expect(blob.type).toBe('text/markdown;charset=utf-8');
        expect(await blob.text()).toBe('# Report');
        vi.advanceTimersByTime(999);
        expect(URL.revokeObjectURL).not.toHaveBeenCalled();
        vi.advanceTimersByTime(1);
        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:jahia/2');
    });
});
