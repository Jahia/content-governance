import React from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import i18next from 'i18next';
import {initReactI18next} from 'react-i18next';
import {beforeAll, describe, expect, it} from 'vitest';
import {LinksTab} from '../../javascript/audit/tabs/LinksTab.jsx';
import {NS} from '../../javascript/common/i18n.js';
import en from '../../main/resources/javascript/locales/en.json';

const h = React.createElement;

/** The Links section with the card of one rule, as the check of the server gives its findings (audit/pageCheck.js). */
const linksWith = (rule, items) => renderToStaticMarkup(h(LinksTab, {result: {
    recommendations: [{key: rule, rule, severity: 'critical', params: {count: items.length}, items, title: 'Title', detail: 'Detail'}]
}}));

// The words that an editor reads, from the English bundle (it holds the namespace): the reason of a broken link is a
// code of the check
beforeAll(() => i18next.use(initReactI18next).init({lng: 'en', ns: [NS], defaultNS: NS, resources: {en}}));

describe('LinksTab', () => {
    it('says why each broken link is broken, in the words of the interface rather than the code of the check', () => {
        const markup = linksWith('links.broken', [
            {text: '/sites/digitall/home/about', context: 'not_published'},
            {text: '/sites/digitall/home/gone', context: 'missing'}
        ]);

        expect(markup).toContain('/sites/digitall/home/about');
        expect(markup).toContain('Not published');
        expect(markup).toContain('Missing');
        expect(markup).not.toContain('not_published');
    });

    it('shows a reason it has no words for as the check gives it', () => {
        expect(linksWith('links.broken', [{text: '/sites/digitall/home/about', context: 'moved'}])).toContain('moved');
    });

    it('leaves the occurrences of the other rules of the section as the check gives them', () => {
        const markup = linksWith('links.mixedContent', [{text: 'http://example.com/a.png', context: 'not_published'}]);

        expect(markup).toContain('http://example.com/a.png');
        expect(markup).toContain('not_published');
        expect(markup).not.toContain('Not published');
    });
});
