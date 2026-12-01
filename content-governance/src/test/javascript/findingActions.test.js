import React from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {registry} from '@jahia/ui-extender';
import {actionsOf, developerNote, editTargetOf, fixerOf, quoteOf} from '../../javascript/drawer/actions.js';
import {screenOf} from '../../javascript/drawer/screens.js';
import {availableFixers, drawerFixers, FIXER_TYPE} from '../../javascript/drawer/entries.js';
import {ruleBook} from '../../javascript/audit/rules.js';
import {DrawerEntryContext} from '../../javascript/drawer/DrawerEntryContext.js';
import {HighlightContext} from '../../javascript/audit/HighlightContext.js';
import {FindingCard} from '../../javascript/drawer/FindingCard.jsx';

const h = React.createElement;

afterEach(() => {
    registry.clear();
    vi.restoreAllMocks();
});

describe('the actions that "Fixed by" picks', () => {
    it('reads "Fixed by", and takes an editor for a rule with none or with an unknown value', () => {
        expect(fixerOf({fixer: 'developer'})).toBe('developer');
        expect(fixerOf({fixer: 'administrator'})).toBe('administrator');
        expect(fixerOf({id: 'acme.tone'})).toBe('editor');
        expect(fixerOf({fixer: 'constructor'})).toBe('editor');
        expect(fixerOf(undefined)).toBe('editor');
    });

    it('gives an editor every action but Copy and Open, a developer Highlight and Copy, an administrator Open', () => {
        expect(actionsOf({fixer: 'editor'})).toEqual({highlight: true, edit: true, others: true, fixers: true, copy: false, open: false});
        expect(actionsOf({fixer: 'developer'})).toEqual({highlight: true, edit: false, others: false, fixers: false, copy: true, open: false});
        expect(actionsOf({fixer: 'administrator'})).toEqual({highlight: false, edit: false, others: false, fixers: false, copy: false, open: true});
    });

    it('quotes the wording of an AI review, else the sentence of a long sentence, and nothing blank', () => {
        expect(quoteOf({text: 'Fix a typo', values: {wording: 'teh report', fix: 'the report'}})).toBe('teh report');
        expect(quoteOf({text: '31', values: {sentence: 'A very long sentence.'}})).toBe('A very long sentence.');
        expect(quoteOf({text: '<img>', values: {wording: '  '}})).toBeNull();
        expect(quoteOf({text: '<img>'})).toBeNull();
    });

    it('edits an occurrence only when it names both a content item and a property', () => {
        expect(editTargetOf({contentId: 'a1', property: 'jcr:title'})).toEqual({contentId: 'a1', property: 'jcr:title'});
        expect(editTargetOf({contentId: 'a1'})).toBeNull();
        expect(editTargetOf({property: 'jcr:title'})).toBeNull();
    });

    it('writes the note for a developer: the rule, the page, then the locator, text and context of each occurrence', () => {
        const note = developerNote({
            rule: 'axe.label',
            title: 'Form elements must have labels',
            path: '/sites/digitall/home',
            language: 'en',
            items: [{text: '<input name="q">', context: 'No label', locator: 'form > input'}, {text: ''}]
        }, key => key.toUpperCase());

        expect(note).toBe([
            'RULE: axe.label (Form elements must have labels)',
            'PAGE: /sites/digitall/home (en)',
            '1.',
            '   LOCATOR: form > input',
            '   TEXT: <input name="q">',
            '   CONTEXT: No label'
        ].join('\n'));
    });
});

describe('the screen that fixes a finding of an administrator', () => {
    const routes = {
        'siteSettingsSeo/robots': {label: 'Robots.txt', requiredPermission: 'publish', requireModuleInstalledOnSite: 'robots'},
        'siteSettingsSeo/llms': {label: 'llms:navLabel', requiredPermission: 'publish', requireModuleInstalledOnSite: 'llms'}
    };
    const routeOf = key => routes[key];

    it('opens Robots.txt for a finding of robots.txt and Llms.txt for llms.txt, under Additional › SEO', () => {
        expect(screenOf('geo.robotsPresent', routeOf, {site: 'digitall', language: 'en'})).toEqual({
            key: 'siteSettingsSeo/robots',
            label: 'Robots.txt',
            url: '/jahia/jcontent/digitall/en/apps/siteSettingsSeo/robots',
            permission: 'publish',
            module: 'robots'
        });
        expect(screenOf('geo.llmsPresent', routeOf, {site: 'digitall', language: 'fr'}).url).toBe('/jahia/jcontent/digitall/fr/apps/siteSettingsSeo/llms');
    });

    it('opens nothing for a rule with no screen, or a screen that no module registers', () => {
        expect(screenOf('geo.fetched', routeOf, {site: 'digitall', language: 'en'})).toBeNull();
        expect(screenOf('geo.llmsPresent', () => undefined, {site: 'digitall', language: 'en'})).toBeNull();
        expect(screenOf('toString', routeOf, {site: 'digitall', language: 'en'})).toBeNull();
    });
});

describe('the fixers that the user may run', () => {
    const fixer = (key, isAvailable) => ({key, label: `acme:${key}`, appliesTo: () => true, run: async () => ({proposals: []}), isAvailable});

    it('keeps a fixer with no isAvailable, and one whose isAvailable answers or resolves to true', async () => {
        vi.spyOn(console, 'warn').mockImplementation(() => {});
        const asked = vi.fn(async () => true);
        const fixers = [
            fixer('plain'),
            fixer('sync', () => true),
            fixer('async', asked),
            fixer('refused', async () => false),
            fixer('truthy', () => 'yes'),
            fixer('fails', async () => {
                throw new Error('down');
            })
        ];

        const available = await availableFixers(fixers, {path: '/sites/a/home', language: 'en', panels: ['governance', 'chat']});

        expect(available.map(item => item.key)).toEqual(['plain', 'sync', 'async']);
        expect(asked).toHaveBeenCalledWith({path: '/sites/a/home', language: 'en', panels: ['governance', 'chat']});
    });
});

describe('the card of a finding', () => {
    const RULES = ruleBook([
        {id: 'seo.title', subdomain: 'seo', evaluator: 'threshold', severity: 'moderate', fixer: 'editor'},
        {id: 'axe.label', subdomain: 'accessibility', evaluator: 'axe', severity: 'serious', fixer: 'developer'},
        {id: 'geo.llmsPresent', subdomain: 'geo.files', evaluator: 'geo', severity: 'minor', fixer: 'administrator'}
    ]);
    const highlight = {byLocator: () => true, byText: () => true};
    const render = (finding, context = {}) => {
        registry.add(FIXER_TYPE, 'suggest', {label: 'acme:suggest', appliesTo: () => true, run: async () => ({proposals: []})});
        const value = {path: '/sites/a/home', language: 'en', findings: [], actions: [], panels: [], fixers: drawerFixers(),
            ruleOf: id => RULES.find(id), previewDocument: () => null, onEdit: () => {}, ...context};
        return renderToStaticMarkup(h(DrawerEntryContext.Provider, {value},
            h(HighlightContext.Provider, {value: highlight}, h(FindingCard, {finding, findingKey: `audit.x.${finding.rule}`, level: 'moderate'}))));
    };

    it('gives a finding that an editor fixes its fixes and Highlight, and no Copy', () => {
        const markup = render({rule: 'seo.title', severity: 'moderate', title: 'Title too long', detail: '', items: [{text: '92', locator: 'title'}]});

        expect(markup).toContain('data-fixer="suggest"');
        expect(markup).toContain('audit.a11y.highlight');
        expect(markup).not.toContain('data-finding-action="copy"');
    });

    it('gives a finding that a developer fixes Highlight and Copy for a developer, and no fix', () => {
        const markup = render({rule: 'axe.label', severity: 'serious', title: 'Form elements must have labels', detail: '',
            items: [{text: '<input>', locator: 'form > input'}]});

        expect(markup).not.toContain('data-fixer');
        expect(markup).toContain('audit.a11y.highlight');
        expect(markup).toContain('data-finding-action="copy"');
    });

    it('gives a finding that an administrator fixes neither a fix, nor Highlight, nor Copy', () => {
        const markup = render({rule: 'geo.llmsPresent', severity: 'minor', title: 'llms.txt is served', detail: '', items: [{text: '404', locator: 'body'}]});

        expect(markup).not.toContain('data-fixer');
        expect(markup).not.toContain('audit.a11y.highlight');
        expect(markup).not.toContain('data-finding-action="copy"');
    });

    it('shows Highlight only on an occurrence with a locator or a quote', () => {
        const markup = render({rule: 'seo.title', severity: 'moderate', title: 'Tone', detail: '', items: [
            {text: 'no place'},
            {text: 'Fix a typo', values: {wording: 'teh report'}}
        ]}, {fixers: []});

        expect(markup.match(/audit\.a11y\.highlight/g)).toHaveLength(1);
    });

    it('offers no fix that the user may not run', () => {
        const markup = render({rule: 'seo.title', severity: 'moderate', title: 'Title too long', detail: '', items: [{text: '92'}]}, {fixers: []});

        expect(markup).not.toContain('data-fixer');
    });
});
