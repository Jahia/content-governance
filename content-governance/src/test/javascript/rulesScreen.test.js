// @vitest-environment jsdom
import React from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {act, cleanup, fireEvent, render, screen, within} from '@testing-library/react';
import {registry} from '@jahia/ui-extender';
import {useMutation, useQuery} from '@apollo/client';
import {useNodeChecks} from '@jahia/data-helper';
import {DefaultRulesScreen, RulesScreen, SYSTEM_SITE} from '../../javascript/layout/RulesScreen.jsx';
import {RESET_LAYOUT, RULES_SCREEN, SAVE_LAYOUT} from '../../javascript/layout/layout.gql.js';
import {PANEL_TYPE, TAB_TARGET, TAB_TYPE} from '../../javascript/drawer/entries.js';

const h = React.createElement;

// The screen reads the host's client and node checks, which the test gives
vi.mock('@apollo/client', async importOriginal => ({...await importOriginal(), useQuery: vi.fn(), useMutation: vi.fn()}));
vi.mock('@jahia/data-helper', () => ({useNodeChecks: vi.fn()}));

const SITE = 'digitall';

const domains = () => [
    {id: 'quality', label: 'Quality', help: 'The quality of the page', panel: 'governance', switchedOn: true, isNew: false, subdomains: [
        {id: 'seo', label: 'SEO', help: 'Search engines', switchedOn: true, isNew: false},
        {id: 'links', label: 'Links', help: null, switchedOn: false, isNew: true}
    ]},
    {id: 'geo', label: 'GEO', help: null, panel: 'governance', switchedOn: true, isNew: true, subdomains: [
        {id: 'geo.citations', label: 'AI citations', help: null, switchedOn: true, isNew: false}
    ]}
];
const rules = () => [
    {id: 'seo.title', label: 'Title length', subdomain: 'seo', order: 1, severity: 'moderate', switchedOn: true, isNew: false},
    {id: 'seo.canonical', label: null, subdomain: 'seo', order: 2, severity: 'minor', switchedOn: false, isNew: true}
];

/** What RULES_SCREEN answers for a site. */
const screenData = ({canEdit = true, saved = true, off = []} = {}) => ({
    contentGovernance: {
        siteSettings: {siteKey: SITE, moduleEnabled: true, canEdit},
        siteLayout: {saved, off},
        contentDomains: domains(),
        contentRules: rules()
    }
});

let query;
let mutations;

/** The mutations of the screen, by their document: each a spy and its state. */
function givenMutations(overrides = {}) {
    mutations = new Map([
        [SAVE_LAYOUT, {run: vi.fn(async () => ({data: {contentGovernance: {saveSiteLayout: {saved: true}}}})), state: {loading: false, error: undefined}}],
        [RESET_LAYOUT, {run: vi.fn(async () => ({data: {contentGovernance: {resetSiteLayout: {saved: false}}}})), state: {loading: false, error: undefined}}]
    ]);
    Object.entries(overrides).forEach(([name, change]) => {
        const doc = name === 'save' ? SAVE_LAYOUT : RESET_LAYOUT;
        mutations.set(doc, {...mutations.get(doc), ...change});
    });
    useMutation.mockImplementation(doc => [mutations.get(doc).run, mutations.get(doc).state]);
}

function givenQuery(answer) {
    query = {data: undefined, loading: false, error: undefined, refetch: vi.fn(async () => ({})), ...answer};
    useQuery.mockImplementation(() => query);
}

const showSite = () => render(h(RulesScreen, {siteKey: SITE}));
const domainCard = id => document.querySelector(`[data-domain="${id}"]`);
const subdomainRow = id => document.querySelector(`[data-subdomain="${id}"]`);
const switchOf = name => screen.getByRole('checkbox', {name});
const saveButton = () => screen.getByRole('button', {name: 'rulesScreen.save'});
const resetButton = () => screen.getByRole('button', {name: 'rulesScreen.reset'});
const order = () => [...document.querySelectorAll('[data-domain]')].map(el => `${el.dataset.domain}:${[...el.querySelectorAll('[data-subdomain]')].map(s => s.dataset.subdomain).join(',')}`);
const savedLayout = () => JSON.parse(mutations.get(SAVE_LAYOUT).run.mock.calls[0][0].variables.layout);

beforeEach(() => {
    useNodeChecks.mockReturnValue({checksResult: true, loading: false});
    givenQuery({data: screenData()});
    givenMutations();
});

afterEach(() => {
    cleanup();
    registry.clear();
    vi.clearAllMocks();
    vi.restoreAllMocks();
});

describe('RulesScreen before the layout is read', () => {
    it('checks the module and site-admin on the site, and shows nothing meanwhile', () => {
        useNodeChecks.mockReturnValue({checksResult: undefined, loading: true});
        const {container} = showSite();

        expect(container.innerHTML).toBe('');
        expect(useNodeChecks).toHaveBeenCalledWith({path: '/sites/digitall'}, {requireModuleInstalledOnSite: ['content-governance'], requiredPermission: ['site-admin']});
        expect(useQuery).not.toHaveBeenCalled();
    });

    it('says the module is not on the site, or the user may not arrange it', () => {
        useNodeChecks.mockReturnValue({checksResult: false, loading: false});
        showSite();

        expect(screen.getByText('rulesScreen.notEnabled')).toBeTruthy();
        expect(useQuery).not.toHaveBeenCalled();
    });

    it('reads the layout of the site from the network, in the language of the interface', () => {
        givenQuery({loading: true});
        showSite();

        expect(screen.getByText('loading')).toBeTruthy();
        expect(useQuery).toHaveBeenCalledWith(RULES_SCREEN, {variables: {siteKey: SITE, language: 'en'}, fetchPolicy: 'network-only'});
    });

    it('says the layout could not be read', () => {
        givenQuery({error: new Error('Forbidden')});
        showSite();
        expect(screen.getByText('rulesScreen.loadError')).toBeTruthy();

        cleanup();
        givenQuery({data: {contentGovernance: null}});
        showSite();
        expect(screen.getByText('rulesScreen.loadError')).toBeTruthy();
    });
});

describe('RulesScreen layout', () => {
    it('shows the domains, their subdomains and the switches the site keeps', () => {
        showSite();

        expect(order()).toEqual(['quality:seo,links', 'geo:geo.citations']);
        expect(switchOf('Quality').checked).toBe(true);
        expect(switchOf('Links').checked).toBe(false);
        expect(domainCard('quality').textContent).toContain('The quality of the page');
        // AI citations read BotRank
        expect(subdomainRow('geo.citations').textContent).toContain('settings.needsBotRank');
        expect(domainCard('geo').textContent).toContain('rulesScreen.new');
        expect(screen.getByText('rulesScreen.stateSaved')).toBeTruthy();
        expect(saveButton().disabled).toBe(true);
    });

    it('opens the rules of a subdomain, named by their label or their id', () => {
        showSite();
        const toggleRules = within(subdomainRow('seo')).getByRole('button', {name: 'rulesScreen.rules'});
        expect(toggleRules.getAttribute('aria-expanded')).toBe('false');
        fireEvent.click(toggleRules);

        expect(toggleRules.getAttribute('aria-expanded')).toBe('true');
        expect([...document.querySelectorAll('[data-rule]')].map(el => el.dataset.rule)).toEqual(['seo.title', 'seo.canonical']);
        expect(switchOf('Title length').checked).toBe(true);
        expect(switchOf('seo.canonical').checked).toBe(false);
        expect(document.querySelector('[data-rule="seo.title"]').textContent).toContain('seo.title');

        fireEvent.click(within(subdomainRow('links')).getByRole('button', {name: 'rulesScreen.rules'}));
        expect(subdomainRow('links').textContent).toContain('rulesScreen.noRule');
    });

    it('cannot switch an item whose parent is off', () => {
        givenQuery({data: screenData({off: ['geo']})});
        showSite();
        fireEvent.click(within(subdomainRow('links')).getByRole('button', {name: 'rulesScreen.rules'}));

        expect(switchOf('GEO').checked).toBe(false);
        expect(switchOf('AI citations').disabled).toBe(true);
        expect(switchOf('SEO').disabled).toBe(false);
        fireEvent.click(within(subdomainRow('seo')).getByRole('button', {name: 'rulesScreen.rules'}));
        expect(switchOf('Title length').disabled).toBe(false);
    });

    it('cannot switch a domain whose panel the site switched off', () => {
        givenQuery({data: screenData({off: ['governance']})});
        showSite();

        expect(switchOf('Quality').disabled).toBe(true);
        expect(switchOf('SEO').disabled).toBe(true);
    });

    it('shows the layout read-only to a user who may not change it', () => {
        givenQuery({data: screenData({canEdit: false})});
        showSite();

        expect(screen.getByText('rulesScreen.readOnly')).toBeTruthy();
        expect(screen.getAllByRole('checkbox').every(box => box.disabled)).toBe(true);
        expect(domainCard('quality').querySelector('select').disabled).toBe(true);
        expect(domainCard('quality').querySelector('[draggable]')).toBeNull();
    });
});

describe('RulesScreen changes', () => {
    it('saves the layout with an item switched off, then reads it again and says it is saved', async () => {
        showSite();
        fireEvent.click(switchOf('SEO'));
        expect(saveButton().disabled).toBe(false);
        await act(async () => fireEvent.click(saveButton()));

        expect(mutations.get(SAVE_LAYOUT).run).toHaveBeenCalledWith({variables: {siteKey: SITE, layout: expect.any(String)}});
        expect(savedLayout().off).toEqual(['links', 'seo', 'seo.canonical']);
        expect(query.refetch).toHaveBeenCalled();
        expect(screen.getByText('rulesScreen.savedTitle')).toBeTruthy();
    });

    it('has nothing to save once a change is undone', () => {
        showSite();
        fireEvent.click(switchOf('SEO'));
        fireEvent.click(switchOf('SEO'));

        expect(saveButton().disabled).toBe(true);
    });

    it('says the layout could not be saved, and keeps the draft', async () => {
        givenMutations({save: {state: {loading: false, error: new Error('Forbidden')}, run: vi.fn(async () => {
            throw new Error('Forbidden');
        })}});
        showSite();
        fireEvent.click(switchOf('SEO'));
        await act(async () => fireEvent.click(saveButton()));

        expect(screen.getByRole('alert').textContent).toContain('rulesScreen.error');
        expect(query.refetch).not.toHaveBeenCalled();
        expect(switchOf('SEO').checked).toBe(false);
    });

    it('takes no change while a save runs', () => {
        givenMutations({save: {state: {loading: true, error: undefined}}});
        showSite();

        expect(switchOf('SEO').disabled).toBe(true);
        expect(saveButton().disabled).toBe(true);
    });

    it('moves a domain down, and a subdomain into another domain, from the Move to menu', () => {
        showSite();
        fireEvent.change(domainCard('quality').querySelector('select'), {target: {value: 'down'}});
        expect(order()).toEqual(['geo:geo.citations', 'quality:seo,links']);

        const into = subdomainRow('links').querySelector('select');
        expect([...into.options].map(option => option.textContent)).toContain('GEO');
        fireEvent.change(into, {target: {value: 'into:geo'}});
        expect(order()).toEqual(['geo:geo.citations,links', 'quality:seo']);
        expect(saveButton().disabled).toBe(false);
    });

    it('offers to move a rule into a subdomain named with its domain, and cannot move the first item up', () => {
        showSite();
        fireEvent.click(within(subdomainRow('seo')).getByRole('button', {name: 'rulesScreen.rules'}));
        const menu = document.querySelector('[data-rule="seo.title"] select');
        const options = Object.fromEntries([...menu.options].map(option => [option.value, option]));

        expect(options.up.disabled).toBe(true);
        expect(options.down.disabled).toBe(false);
        expect(options['into:geo.citations'].textContent).toBe('GEO › AI citations');
    });

    it('moves an item by drag and drop onto another of its level', () => {
        showSite();
        const dataTransfer = {setData: vi.fn(), setDragImage: vi.fn(), effectAllowed: null};
        fireEvent.dragStart(subdomainRow('links').querySelector('[draggable]'), {dataTransfer});
        expect(dataTransfer.setData).toHaveBeenCalledWith('text/plain', 'links');
        expect(dataTransfer.effectAllowed).toBe('move');

        fireEvent.dragOver(subdomainRow('geo.citations'), {dataTransfer});
        expect(subdomainRow('geo.citations').className).toContain('over');
        fireEvent.drop(subdomainRow('geo.citations'), {dataTransfer});

        expect(order()).toEqual(['quality:seo', 'geo:links,geo.citations']);
    });

    it('drops a subdomain last into a domain, and refuses a domain onto a subdomain', () => {
        showSite();
        const dataTransfer = {setData: vi.fn(), setDragImage: vi.fn()};
        fireEvent.dragStart(subdomainRow('seo').querySelector('[draggable]'), {dataTransfer});
        fireEvent.drop(domainCard('geo').firstChild, {dataTransfer});
        expect(order()).toEqual(['quality:links', 'geo:geo.citations,seo']);

        fireEvent.dragStart(domainCard('geo').querySelector('[draggable]'), {dataTransfer});
        fireEvent.drop(subdomainRow('links'), {dataTransfer});
        fireEvent.dragEnd(domainCard('geo').querySelector('[draggable]'));
        expect(order()).toEqual(['quality:links', 'geo:geo.citations,seo']);
    });
});

describe('RulesScreen reset', () => {
    it('cannot reset a site that keeps the defaults', () => {
        givenQuery({data: screenData({saved: false})});
        showSite();

        expect(resetButton().disabled).toBe(true);
        expect(screen.getByText('rulesScreen.stateDefaults')).toBeTruthy();
    });

    it('asks to confirm, then gives the site the defaults and reads them again', async () => {
        showSite();
        fireEvent.click(resetButton());
        const dialog = screen.getByRole('alertdialog');
        fireEvent.click(within(dialog).getByRole('button', {name: 'rulesScreen.resetCancel'}));
        expect(screen.queryByRole('alertdialog')).toBeNull();
        expect(mutations.get(RESET_LAYOUT).run).not.toHaveBeenCalled();

        fireEvent.click(resetButton());
        await act(async () => fireEvent.click(screen.getByRole('button', {name: 'rulesScreen.resetDo'})));

        expect(mutations.get(RESET_LAYOUT).run).toHaveBeenCalledWith({variables: {siteKey: SITE}});
        expect(query.refetch).toHaveBeenCalled();
        expect(screen.getByText('rulesScreen.resetDoneTitle')).toBeTruthy();
    });
});

describe('RulesScreen panels and tabs of other modules', () => {
    const component = () => null;

    beforeEach(() => {
        registry.add(PANEL_TYPE, 'governance', {label: 'content-governance:drawer.title', buttonLabel: 'b', component});
        registry.add(PANEL_TYPE, 'chat', {label: 'ai-assistant:chat.title', buttonLabel: 'c', settingsHelp: 'ai-assistant:chat.help', component});
        registry.add(TAB_TYPE, 'review', {
            targets: [`${TAB_TARGET}:10`], label: 'ai-assistant:review.tab', component,
            tabs: [{id: 'tone', label: 'ai-assistant:review.tone'}, {id: 'bad id!', label: 'x'}]
        });
        // A tab of the module is a domain of the tree, never another module's tab
        registry.add(TAB_TYPE, 'quality', {targets: [`${TAB_TARGET}:1`], label: 'content-governance:quality', component});
    });

    it('switches the panels of the drawer, and the tabs of other modules with their parts', async () => {
        showSite();

        expect([...document.querySelectorAll('[data-panel]')].map(el => el.dataset.panel)).toEqual(['governance', 'chat']);
        expect(document.querySelector('[data-panel="chat"]').textContent).toContain('ai-assistant:chat.help');
        expect([...document.querySelectorAll('[data-tab]')].map(el => el.dataset.tab)).toEqual(['review']);
        expect([...document.querySelectorAll('[data-part]')].map(el => el.dataset.part)).toEqual(['review.tone']);

        fireEvent.click(switchOf('ai-assistant:review.tab'));
        expect(switchOf('ai-assistant:review.tone').disabled).toBe(true);
        fireEvent.click(document.querySelector('[data-panel="chat"] input'));
        await act(async () => fireEvent.click(saveButton()));

        expect(savedLayout().off).toEqual(['chat', 'links', 'review', 'seo.canonical']);
    });

    it('cannot switch the tabs of other modules while the governance panel is off', () => {
        givenQuery({data: screenData({off: ['governance']})});
        showSite();

        expect(switchOf('ai-assistant:review.tab').disabled).toBe(true);
    });
});

describe('DefaultRulesScreen', () => {
    it('arranges the defaults of every site in the tree of the system site, with no panel nor reset', () => {
        registry.add(PANEL_TYPE, 'chat', {label: 'ai-assistant:chat.title', buttonLabel: 'c', component: () => null});
        givenQuery({data: screenData({canEdit: false, off: ['governance']})});
        render(h(DefaultRulesScreen));

        expect(useQuery.mock.calls[0][1].variables.siteKey).toBe(SYSTEM_SITE);
        expect(useNodeChecks).not.toHaveBeenCalled();
        expect(screen.getByText('rulesScreen.defaultsTitle')).toBeTruthy();
        expect(screen.getByText('rulesScreen.defaultsIntro')).toBeTruthy();
        expect(screen.queryByRole('button', {name: 'rulesScreen.reset'})).toBeNull();
        expect(document.querySelector('[data-panels]')).toBeNull();
        // The route shows to a server administrator only, and a panel switched off never locks the defaults
        expect(screen.queryByText('rulesScreen.readOnly')).toBeNull();
        expect(switchOf('Quality').disabled).toBe(false);
    });
});
