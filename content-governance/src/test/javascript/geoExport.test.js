import {describe, expect, it} from 'vitest';
import {scanRows} from '../../javascript/geo/dashboard/exportScan.js';

const t = (key, values) => (values ? `${key}:${JSON.stringify(values)}` : key);

describe('the CSV export of the GEO analysis dashboard', () => {
    it('gives one row per failed check of a content item, with its type in place of a template', () => {
        const scan = {
            language: 'en',
            run: {
                aggregate: {
                    severities: {dateModified: 'important'},
                    rules: {dateModified: 'geo.dateModified'},
                    contentItems: {
                        failures: [{path: '/sites/a/news/two', title: 'Two', type: 'jnt:news', typeLabel: 'News', failed: ['dateModified']}]
                    }
                },
                failures: []
            }
        };

        expect(scanRows(scan, t)).toEqual([
            ['items', 'geo.dateModified', 'score.check.dateModified.label', 'important', 'Two', '/sites/a/news/two', '', 'News']
        ]);
    });

    it('gives no content item row for a scan stored before the items were scored', () => {
        expect(scanRows({language: 'en', run: {aggregate: {}, failures: []}}, t)).toEqual([]);
    });
});
