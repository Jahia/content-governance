// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {AXE_RULE_PREFIX, levelOf, resultOf, runAxe} from '../../javascript/checks/axe.js';

/** A fake axe-core that knows some checks and answers `answer` to every run. */
const fakeAxe = (known, answer) => ({
    getRules: vi.fn(() => known.map(ruleId => ({ruleId}))),
    run: vi.fn(async () => answer),
    configure: vi.fn()
});

const rules = ids => ids.map(id => ({id: `${AXE_RULE_PREFIX}${id}`}));

const EMPTY = {violations: [], incomplete: [], passes: [], inapplicable: [], testEngine: {version: '4.14.1'}};

describe('levelOf', () => {
    it('gives the highest WCAG level among the tags of a check', () => {
        expect(levelOf(['wcag2a'])).toBe('A');
        expect(levelOf(['wcag21a'])).toBe('A');
        expect(levelOf(['wcag2a', 'wcag22aa'])).toBe('AA');
        expect(levelOf(['wcag2aa', 'wcag2aaa'])).toBe('AAA');
    });

    it('calls a check with no WCAG tag a best practice', () => {
        expect(levelOf(['best-practice', 'cat.forms'])).toBe('BP');
        expect(levelOf([])).toBe('BP');
    });
});

describe('resultOf', () => {
    const check = {
        id: 'image-alt', impact: 'critical', tags: ['wcag2a'], help: 'Images must have alternative text',
        helpUrl: 'https://dequeuniversity.com/rules/axe/4.14/image-alt', description: 'Ensures img elements have alt text',
        nodes: [
            {html: '<img src="a.png">', target: ['main', 'img'], failureSummary: 'Fix any of the following'},
            {html: '<img src="b.png">', target: '#hero'}
        ]
    };

    it('fails the rule of a violation, with one finding per element', () => {
        expect(resultOf(check, 'violation', 'axe-core 4.14.1')).toEqual({
            ruleId: 'axe.image-alt',
            passed: false,
            values: {
                outcome: 'violation', axeRule: 'image-alt', impact: 'critical', level: 'A',
                help: check.help, helpUrl: check.helpUrl, description: check.description, nodes: 2, engine: 'axe-core 4.14.1'
            },
            findings: [
                {text: '<img src="a.png">', context: 'Fix any of the following', locator: 'main img'},
                {text: '<img src="b.png">', locator: '#hero'}
            ]
        });
    });

    it('passes a check to review by hand, and still lists its elements', () => {
        const result = resultOf(check, 'incomplete', 'axe-core');
        expect(result.passed).toBe(true);
        expect(result.values.nodes).toBe(2);
        expect(result.findings).toHaveLength(2);
    });

    it('lists no element for a check that passes or does not apply', () => {
        ['pass', 'inapplicable'].forEach(outcome => {
            const result = resultOf(check, outcome, 'axe-core');
            expect(result.passed).toBe(true);
            expect(result.values.nodes).toBe(0);
            expect(result.findings).toEqual([]);
        });
    });

    it('gives a check with no impact, tags or nodes the lowest impact, a best practice level and no finding', () => {
        const result = resultOf({id: 'region'}, 'violation', 'axe-core');
        expect(result.values).toMatchObject({impact: 'minor', level: 'BP', nodes: 0});
        expect(result.findings).toEqual([]);
    });

    it('keeps the first 25 elements of a check, and counts them all', () => {
        const many = {id: 'color-contrast', nodes: Array.from({length: 30}, (unused, n) => ({html: `<p id="p${n}">`, target: [`#p${n}`]}))};
        const result = resultOf(many, 'violation', 'axe-core');
        expect(result.values.nodes).toBe(30);
        expect(result.findings).toHaveLength(25);
        expect(result.findings[0].locator).toBe('#p0');
    });
});

describe('runAxe', () => {
    beforeEach(() => {
        vi.stubGlobal('fetch', vi.fn(async () => ({ok: false})));
    });
    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        document.head.innerHTML = '';
    });

    it('runs only the checks of the rules that this axe-core knows, with every result type', async () => {
        const axe = fakeAxe(['image-alt', 'label'], EMPTY);
        await runAxe({document, window: {axe}, rules: rules(['image-alt', 'label', 'gone-in-4.15']), language: 'en'});
        expect(axe.run).toHaveBeenCalledWith(document, {
            runOnly: {type: 'rule', values: ['image-alt', 'label']},
            resultTypes: ['violations', 'passes', 'incomplete', 'inapplicable']
        });
    });

    it('does not run axe-core when it knows none of the rules', async () => {
        const axe = fakeAxe(['label'], EMPTY);
        await expect(runAxe({document, window: {axe}, rules: rules(['unknown']), language: 'en'})).resolves.toEqual([]);
        expect(axe.run).not.toHaveBeenCalled();
    });

    it('gives one result per check, the most severe group first: a violation wins over a pass of the same check', async () => {
        const axe = fakeAxe(['image-alt', 'label', 'region', 'list'], {
            violations: [{id: 'image-alt', nodes: [{html: '<img>', target: ['img']}]}],
            incomplete: [{id: 'label', nodes: [{html: '<input>', target: ['input']}]}],
            passes: [{id: 'image-alt', nodes: []}, {id: 'region', nodes: []}],
            inapplicable: [{id: 'list'}],
            testEngine: {version: '4.14.1'}
        });
        const results = await runAxe({document, window: {axe}, rules: rules(['image-alt', 'label', 'region', 'list']), language: 'en'});
        expect(results.map(result => [result.ruleId, result.values.outcome, result.passed])).toEqual([
            ['axe.image-alt', 'violation', false],
            ['axe.label', 'incomplete', true],
            ['axe.region', 'pass', true],
            ['axe.list', 'inapplicable', true]
        ]);
        expect(results[0].values.engine).toBe('axe-core 4.14.1');
    });

    it('names the engine without a version when axe-core gives none, and reads no inapplicable list it lacks', async () => {
        const axe = fakeAxe(['region'], {violations: [], incomplete: [], passes: [{id: 'region', nodes: []}]});
        const [result] = await runAxe({document, window: {axe}, rules: rules(['region']), language: 'en'});
        expect(result.values.engine).toBe('axe-core');
    });

    it('gives axe-core the texts of a language the module ships, read from the module', async () => {
        globalThis.contextJsParameters = {contextPath: '/jahia'};
        fetch.mockResolvedValue({ok: true, json: async () => ({lang: 'fr'})});
        const axe = fakeAxe([], EMPTY);
        await runAxe({document, window: {axe}, rules: [], language: 'fr_FR'});
        expect(fetch).toHaveBeenCalledWith('/jahia/modules/content-governance/javascript/apps/axe-locales/fr.json');
        expect(axe.configure).toHaveBeenCalledWith({locale: {lang: 'fr'}});
        delete globalThis.contextJsParameters;
    });

    it('keeps the English texts of axe-core for a language the module does not ship, or a locale it cannot read', async () => {
        const axe = fakeAxe([], EMPTY);
        await runAxe({document, window: {axe}, rules: [], language: 'it'});
        await runAxe({document, window: {axe}, rules: [], language: undefined});
        expect(fetch).not.toHaveBeenCalled();

        // A failed read of the locale must not stop the audit
        vi.spyOn(console, 'warn').mockImplementation(() => {});
        fetch.mockRejectedValueOnce(new Error('offline'));
        await runAxe({document, window: {axe}, rules: [], language: 'de'});
        fetch.mockResolvedValueOnce({ok: false});
        await runAxe({document, window: {axe}, rules: [], language: 'es-ES'});
        expect(axe.configure).not.toHaveBeenCalled();
    });

    it('loads axe-core into the frame with a script when the frame does not have it yet', async () => {
        const axe = fakeAxe([], EMPTY);
        const win = {};
        const running = runAxe({document, window: win, rules: [], language: 'en'});
        const script = document.head.querySelector('script');
        expect(script.getAttribute('src')).toBe('/modules/content-governance/javascript/apps/axe.min.js');
        win.axe = axe;
        script.onload();
        await expect(running).resolves.toEqual([]);
        expect(axe.getRules).toHaveBeenCalled();
    });

    it('fails when the script of axe-core does not load, or loads without axe-core', async () => {
        const failing = runAxe({document, window: {}, rules: [], language: 'en'});
        document.head.querySelector('script').onerror();
        await expect(failing).rejects.toThrow('Could not load axe-core into the preview frame');

        document.head.innerHTML = '';
        const empty = runAxe({document, window: {}, rules: [], language: 'en'});
        document.head.querySelector('script').onload();
        await expect(empty).rejects.toThrow('axe-core failed to initialize in the preview frame');
    });
});
