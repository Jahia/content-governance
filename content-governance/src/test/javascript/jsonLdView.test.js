import React from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {describe, expect, it} from 'vitest';
import {blockText, JsonLdTab} from '../../javascript/audit/tabs/JsonLdTab.jsx';
import {formatAnyOf} from '../../javascript/common/locale.js';
import {measures, pageStateOf, viewResultOf} from '../../javascript/audit/subdomainResults.js';
import {PAGE, viewOf} from '../../javascript/drawer/subdomains.js';
import {pageTabOn} from '../../javascript/drawer/GovernancePanel.jsx';
import styles from '../../javascript/audit/tabs/Tabs.module.css';
import results from '../../javascript/common/results/Results.module.css';

const h = React.createElement;
const view = jsonLd => renderToStaticMarkup(h(JsonLdTab, {jsonLd, recommendations: []}));

/** The Product block of the agency Luxe - Europe of simple-luxe, as seo.tags reads it. */
const PRODUCT = {
    text: '{"@context":"https://schema.org","@type":"Product","name":"Luxe - Europe","url":"https://luxe.example/agencies/luxe-europe"}',
    cut: false,
    types: ['Product'],
    error: null,
    missing: [{type: 'Product', anyOf: ['offers', 'review', 'aggregateRating']}]
};
const WEB_PAGE = {text: '{"@type":"WebPage","name":"Luxe - Europe"}', cut: false, types: ['WebPage'], error: null, missing: []};
const BROKEN = {
    text: '{\n  "@type": "Product",\n  "name": oops\n}',
    cut: false,
    types: [],
    error: {message: "Unrecognized token 'oops'", line: 3, column: 15},
    missing: []
};

describe('the JSON-LD blocks of the page', () => {
    it('is a view of the page check that reads the tags of seo', () => {
        expect(viewOf('geo.schema')).toBe(PAGE);
        expect(viewResultOf('geo.schema')).toBe('seo');
        expect(viewResultOf('seo')).toBe('seo');
        expect(viewResultOf('writing')).toBeNull();
        const audit = {seo: {recommendations: [{rule: 'seo.title', severity: 'serious'}]}};
        expect(measures(audit, 'geo.schema')).toBe(true);
        expect(measures({}, 'geo.schema')).toBe(false);
        expect(pageStateOf(audit, 'geo.schema', rule => (rule === 'seo.title' ? 'seo' : undefined)).count).toBe(0);
        expect(pageTabOn(new Set(['geo.schema']), 'seo')).toBe(true);
        expect(pageTabOn(new Set(['health']), 'jahia')).toBe(true);
        expect(pageTabOn(new Set(['links']), 'seo')).toBe(false);
    });

    it('formats a block that parses, and keeps the text of one that does not', () => {
        expect(blockText(WEB_PAGE)).toBe('{\n  "@type": "WebPage",\n  "name": "Luxe - Europe"\n}');
        expect(blockText(BROKEN)).toBe(BROKEN.text);
        expect(blockText({...WEB_PAGE, cut: true})).toBe(WEB_PAGE.text);
    });

    it('joins the alternatives of a required property with "or"', () => {
        expect(formatAnyOf(['offers', 'review', 'aggregateRating'], 'en')).toMatch(/^offers, review,? or aggregateRating$/);
        expect(formatAnyOf(['offers', 'review'], 'fr')).toBe('offers ou review');
        expect(formatAnyOf(['name'], 'en')).toBe('name');
    });

    it('shows one card per block, titled by its type, with its JSON, what it lacks and Copy', () => {
        const markup = view({count: 2, errors: 0, blocks: [PRODUCT, WEB_PAGE]});

        expect(markup.match(/<article/g)).toHaveLength(2);
        expect(markup).toContain(results.level_moderate);
        expect(markup).toContain(results.level_passed);
        expect(markup).toContain('>Product<');
        expect(markup).toContain('>WebPage<');
        expect(markup).toContain('jsonLd.missing');
        expect(markup).toMatch(/<li>offers, review,? or aggregateRating<\/li>/);
        expect(markup).toContain('&quot;name&quot;: &quot;Luxe - Europe&quot;');
        expect(markup.match(/jsonLd\.copy/g)).toHaveLength(2);
    });

    it('marks the line where a block stops parsing, and says why', () => {
        const markup = view({count: 1, errors: 1, blocks: [BROKEN]});

        expect(markup).toContain(results.level_serious);
        expect(markup).toContain('jsonLd.invalidTitle');
        expect(markup).toContain('jsonLd.parseError');
        const marked = markup.match(new RegExp(`<span class="${styles.jsonLdLine} ${styles.jsonLdErrorLine}">.*?</span>(.*?)\n`, 's'));
        expect(marked[1]).toContain('&quot;name&quot;: oops');
    });

    it('says when the page has no block, when the rule is off, and when the audit predates the blocks', () => {
        expect(view({count: 0, errors: 0, blocks: []})).toContain('jsonLd.noneTitle');
        expect(view(undefined)).toContain('jsonLd.off');
        expect(view({count: 1, errors: 0})).toContain('jsonLd.rerun');
        expect(view({count: 12, errors: 0, blocks: [WEB_PAGE]})).toContain('jsonLd.more');
    });
});
