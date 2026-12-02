import {describe, expect, it} from 'vitest';
import {scanRows} from '../../javascript/audit/dashboard/exportScan.js';

const t = key => `[${key}]`;

describe('scanRows', () => {
    it('gives one row per check that failed on a page, named by the id of its rule', () => {
        const scan = {
            language: 'en',
            run: {
                aggregate: {severities: {title: 'critical'}, rules: {title: 'seo.title'}},
                failures: [{path: '/sites/acme/home/about', title: 'About', template: 'simple', failed: ['title', 'dateModified']}]
            }
        };

        expect(scanRows(scan, t)).toEqual([
            ['seo.title', '[score.check.title.label]', 'critical', 'About', '/sites/acme/home/about', 'simple'],
            ['dateModified', '[score.check.dateModified.label]', undefined, 'About', '/sites/acme/home/about', 'simple']
        ]);
    });

    it('gives no row before the first scan', () => {
        expect(scanRows({language: 'en', run: {status: 'idle'}}, t)).toEqual([]);
    });
});
