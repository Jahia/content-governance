import React from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {afterEach, describe, expect, it} from 'vitest';
import {openableUrl} from '../../javascript/common/url.js';
import {wordedFinding} from '../../javascript/audit/ruleText.js';
import {rulePlaces} from '../../javascript/drawer/layout.js';
import {geoStateOf, scoreCardsOf} from '../../javascript/geo/geoState.js';
import {Recommendations} from '../../javascript/audit/tabs/Recommendations.jsx';
import {SectionFindingsContext} from '../../javascript/drawer/SectionFindingsContext.js';

const h = React.createElement;
const jcontent = globalThis.location;

afterEach(() => {
    globalThis.location = jcontent;
});

describe('an address that the editor opens', () => {
    it('takes the host of jContent in place of the host that the server rendered for itself', () => {
        globalThis.location = {href: 'https://catelyn.example/jahia/jcontent/luxe/en/pages/home', origin: 'https://catelyn.example'};

        expect(openableUrl('http://localhost/files/live/sites/luxe/files/home.jpg'))
            .toBe('https://catelyn.example/files/live/sites/luxe/files/home.jpg');
        expect(openableUrl('http://localhost:8080/sites/luxe/home.html')).toBe('https://catelyn.example/sites/luxe/home.html');
        expect(openableUrl('https://luxe.example/agencies/luxe-europe')).toBe('https://luxe.example/agencies/luxe-europe');
        expect(openableUrl('images/card.png', 'http://localhost/cms/render/default/en/sites/luxe/home.html'))
            .toBe('https://catelyn.example/cms/render/default/en/sites/luxe/images/card.png');
        expect(openableUrl(null)).toBeNull();
    });
});

describe('the words of a finding', () => {
    const texts = {
        'findings.missingTag': 'The page has no {{tag}} tag',
        'findings.missingProperties': 'The JSON-LD {{type}} lacks a required property: {{properties}}'
    };
    const t = (key, params) => texts[key].replaceAll(/\{\{(\w+)\}\}/g, (whole, name) => params[name]);
    const exists = key => key in texts;

    it('words a finding that names its problem, with a list joined by "or"', () => {
        expect(wordedFinding({values: {problem: 'missingTag', tag: 'og:image'}}, t, exists, 'en')).toBe('The page has no og:image tag');
        expect(wordedFinding({values: {problem: 'missingProperties', type: 'Product', properties: ['offers', 'review']}}, t, exists, 'en'))
            .toBe('The JSON-LD Product lacks a required property: offers or review');
    });

    it('leaves a finding with no problem, or a problem the drawer does not know, to its text', () => {
        expect(wordedFinding({text: '<head>'}, t, exists, 'en')).toBeNull();
        expect(wordedFinding({values: {problem: 'unknown'}}, t, exists, 'en')).toBeNull();
    });
});

describe('the cards of the score', () => {
    const domains = [{subdomains: [{id: 'seo'}, {id: 'geo.score'}, {id: 'geo.files'}]}];
    const rules = [
        {id: 'seo.title', subdomain: 'seo', enabled: true},
        {id: 'geo.llmsPresent', subdomain: 'geo.files', enabled: true},
        {id: 'geo.fetched', subdomain: 'geo.crawlers', enabled: true},
        {id: 'acme.score', subdomain: 'geo.score', enabled: true}
    ];
    const report = {
        published: true,
        score: {criticalFailed: 3, checks: [
            {id: 'title', rule: 'seo.title', passed: false, severity: 'critical'},
            {id: 'llms', rule: 'geo.llmsPresent', passed: false, severity: 'critical'},
            {id: 'fetched', rule: 'geo.fetched', passed: false, severity: 'critical'},
            {id: 'acme', rule: 'acme.score', passed: false, severity: 'important'},
            {id: 'ok', rule: 'seo.canonical', passed: true, severity: 'important'}
        ]}
    };

    it('leaves out a check whose rule another section of the drawer shows', () => {
        const places = rulePlaces(rules, domains);
        const elsewhere = rule => places.shownElsewhere(rule, 'geo.score');

        expect(scoreCardsOf(report, elsewhere).map(check => check.id)).toEqual(['fetched', 'acme']);
        expect(geoStateOf({report}, 'geo.score', new Set(), elsewhere).count).toBe(1);
        expect(scoreCardsOf(report).map(check => check.id)).toEqual(['title', 'llms', 'fetched', 'acme']);
    });

    it('keeps every check when the layout is not known', () => {
        expect(rulePlaces(rules).shownElsewhere('seo.title', 'geo.score')).toBe(false);
    });
});

describe('an empty list of recommendations', () => {
    it('says nothing when another check found something in the section', () => {
        const list = h(Recommendations, {items: [], ns: 'recs', tab: 'other'});

        expect(renderToStaticMarkup(list)).toContain('recs.none');
        expect(renderToStaticMarkup(h(SectionFindingsContext.Provider, {value: true}, list))).toBe('');
    });
});
