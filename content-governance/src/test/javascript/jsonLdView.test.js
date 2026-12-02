import React from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {describe, expect, it} from 'vitest';
import {blockText, JsonLdBlocks} from '../../javascript/audit/tabs/JsonLdBlocks.jsx';
import {SeoTab} from '../../javascript/audit/tabs/SeoTab.jsx';
import {formatAnyOf} from '../../javascript/common/locale.js';
import {viewResultOf} from '../../javascript/audit/subdomainResults.js';
import {viewOf} from '../../javascript/drawer/subdomains.js';
import {pageTabOn} from '../../javascript/drawer/GovernancePanel.jsx';
import styles from '../../javascript/audit/tabs/Tabs.module.css';
import results from '../../javascript/common/results/Results.module.css';

const h = React.createElement;
const view = jsonLd => renderToStaticMarkup(h(JsonLdBlocks, {jsonLd, isOpen: true}));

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

/** The tags of a page as seo.tags reads them, with its JSON-LD blocks. */
const seoResult = jsonLd => ({
    recommendations: [],
    title: {text: 'Luxe - Europe', length: 13},
    description: {text: '', length: 0},
    canonical: null,
    robots: {noindex: false, content: ''},
    og: {},
    twitterCard: null,
    jsonLd,
    lang: {htmlLang: 'en', expected: 'en'},
    hreflang: 0,
    imagesWithoutAlt: 0,
    totalImages: 0
});

describe('the JSON-LD blocks of the page', () => {
    it('shows in SEO, with no section of its own', () => {
        expect(viewOf('geo.schema')).toBeNull();
        expect(viewResultOf('geo.schema')).toBeNull();
        expect(viewResultOf('seo')).toBe('seo');
        expect(pageTabOn(new Set(['seo']), 'seo')).toBe(true);
        expect(pageTabOn(new Set(['health']), 'jahia')).toBe(true);
        expect(pageTabOn(new Set(['links']), 'seo')).toBe(false);
    });

    it('folds the blocks under the JSON-LD line of the tags that pass', () => {
        const markup = renderToStaticMarkup(h(SeoTab, {result: seoResult({count: 1, errors: 0, blocks: [WEB_PAGE]})}));
        const passed = markup.slice(markup.indexOf(`<details class="${results.passed}"`));

        expect(passed).toContain('seo.fields.jsonLd');
        expect(passed).toContain('jsonLd.show');
        expect(passed).toContain('&quot;name&quot;: &quot;Luxe - Europe&quot;');
        expect(markup.match(/jsonLd\.show/g)).toHaveLength(1);
    });

    it('folds the blocks under the cards while a block fails, out of the tags that pass', () => {
        const markup = renderToStaticMarkup(h(SeoTab, {result: seoResult({count: 1, errors: 1, blocks: [BROKEN]})}));

        expect(markup).toContain('jsonLd.show');
        expect(markup.match(/jsonLd\.show/g)).toHaveLength(1);
        expect(markup.indexOf('jsonLd.show')).toBeLessThan(markup.indexOf(`class="${results.passed}"`));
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

    it('shows nothing for a page with no block or with the rule off, and asks to run again an audit that predates the blocks', () => {
        expect(view({count: 0, errors: 0, blocks: []})).toBe('');
        expect(view(undefined)).toBe('');
        expect(view({count: 1, errors: 0})).toContain('jsonLd.rerun');
        expect(view({count: 12, errors: 0, blocks: [WEB_PAGE]})).toContain('jsonLd.more');
    });
});
