// @vitest-environment jsdom
import React from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {act, cleanup, fireEvent, render, renderHook, screen} from '@testing-library/react';
import {FixAllBar, FixerButton, FixerState, PAGE, useFixRuns} from '../../javascript/drawer/Fixers.jsx';

const h = React.createElement;

const PATH = '/sites/digitall/home';
const FINDING = {key: 'axe.image-alt', items: [{text: 'bike.jpg'}, {text: 'shop.jpg'}, {text: 'team.jpg'}, {text: 'map.png'}, {text: 'logo.svg'}]};

/** A fixer whose runs answer when the test says so, in the order they started. */
function deferredFixer({apply} = {}) {
    const calls = [];
    const fixer = {
        key: 'alt',
        label: 'acme:fixers.alt.label',
        run: vi.fn(context => new Promise((resolve, reject) => {
            calls.push({context, resolve, reject});
        })),
        ...(apply ? {apply} : {})
    };
    return {fixer, calls};
}

const answering = (answer, extra = {}) => ({key: 'alt', label: 'acme:fixers.alt.label', run: vi.fn(async () => answer), ...extra});
const proposals = (...texts) => ({proposals: texts.map(text => ({text, original: '', reason: `because ${text}`}))});

const renderFixes = (props = {}) => renderHook(p => useFixRuns(p), {
    initialProps: {finding: FINDING, path: PATH, language: 'en', ...props}
});

const flush = () => act(async () => {
    await new Promise(resolve => {
        setTimeout(resolve, 0);
    });
});

beforeEach(() => {
    vi.spyOn(console, 'warn').mockImplementation(() => {});
});

afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
});

describe('useFixRuns one target', () => {
    it('runs the fixer on an occurrence with what it needs, then offers its proposals, the first chosen', async () => {
        const previewDocument = vi.fn(() => document);
        const fixer = answering({proposals: [{text: 'A red bike'}, {text: 42}, null, {text: 'A bike'}], note: 'Model: small'});
        const {result} = renderFixes({previewDocument});
        act(() => result.current.start(fixer, 0));
        expect(result.current.runs[0]).toMatchObject({status: 'running', isBulk: false, fixer});
        await flush();

        const context = fixer.run.mock.calls[0][0];
        expect(context).toMatchObject({finding: FINDING, occurrence: FINDING.items[0], path: PATH, language: 'en', document});
        expect(context.signal).toBeInstanceOf(AbortSignal);
        // A proposal with no text is never offered
        expect(result.current.runs[0]).toMatchObject({
            status: 'ready', proposals: [{text: 'A red bike'}, {text: 'A bike'}], note: 'Model: small', chosen: 0, text: 'A red bike'
        });
    });

    it('runs a finding with no occurrence on the page, with no preview when the drawer has none', async () => {
        const fixer = answering(proposals('Page title'));
        const {result} = renderFixes();
        act(() => result.current.start(fixer, PAGE));
        await flush();

        expect(fixer.run.mock.calls[0][0]).toMatchObject({occurrence: null, document: null});
        expect(result.current.runs[PAGE].status).toBe('ready');
    });

    it('says the fixer had nothing to propose, with its note', async () => {
        const {result} = renderFixes();
        act(() => result.current.start(answering({proposals: [], note: 'The image is decorative'}), 0));
        await flush();
        expect(result.current.runs[0]).toMatchObject({status: 'error', error: null, note: 'The image is decorative'});

        act(() => result.current.start(answering(undefined), 1));
        await flush();
        expect(result.current.runs[1]).toMatchObject({status: 'error', error: null, note: null});
    });

    it('keeps the message of a fixer that failed', async () => {
        const {result} = renderFixes();
        act(() => result.current.start(answering(null, {run: vi.fn(async () => {
            throw new Error('The model is not available');
        })}), 0));
        act(() => result.current.start(answering(null, {run: vi.fn(() => Promise.reject('quota'))}), 1));
        await flush();

        expect(result.current.runs[0]).toMatchObject({status: 'error', error: 'The model is not available'});
        expect(result.current.runs[1]).toMatchObject({status: 'error', error: 'quota'});
    });

    it('cancels a run: its signal aborts, the target shows its button again, and a late answer is ignored', async () => {
        const {fixer, calls} = deferredFixer();
        const {result} = renderFixes();
        act(() => result.current.start(fixer, 0));
        await flush();
        act(() => result.current.cancel(0));

        expect(calls[0].context.signal.aborted).toBe(true);
        expect(result.current.runs).toEqual({});
        await act(async () => calls[0].resolve(proposals('late')));
        expect(result.current.runs).toEqual({});
    });

    it('regenerates: the run before is aborted and only the new one answers', async () => {
        const {fixer, calls} = deferredFixer();
        const {result} = renderFixes();
        act(() => result.current.start(fixer, 0));
        await flush();
        act(() => result.current.start(fixer, 0));
        await flush();
        await act(async () => calls[1].resolve(proposals('new')));
        await act(async () => calls[0].reject(new Error('aborted')));

        expect(calls[0].context.signal.aborted).toBe(true);
        expect(result.current.runs[0]).toMatchObject({status: 'ready', text: 'new'});
    });

    it('lets the editor pick a proposal and change its text', async () => {
        const {result} = renderFixes();
        act(() => result.current.start(answering(proposals('One', 'Two')), 0));
        await flush();
        act(() => result.current.edit(0, 'One, edited'));
        expect(result.current.runs[0]).toMatchObject({chosen: 0, text: 'One, edited'});

        act(() => result.current.choose(0, 1));
        expect(result.current.runs[0]).toMatchObject({chosen: 1, text: 'Two'});
    });

    it('applies the chosen proposal with the text as the editor left it', async () => {
        const apply = vi.fn(async () => {});
        const {result} = renderFixes();
        act(() => result.current.start(answering(proposals('One', 'Two'), {apply}), 3));
        await flush();
        act(() => result.current.choose(3, 1));
        act(() => result.current.edit(3, 'Two, edited'));
        let applying;
        act(() => {
            applying = result.current.apply(3);
        });
        expect(result.current.runs[3]).toMatchObject({isApplying: true, applyError: null});
        await act(() => applying);

        expect(apply).toHaveBeenCalledWith({
            proposal: {text: 'Two, edited', original: '', reason: 'because Two'},
            finding: FINDING, occurrence: FINDING.items[3], path: PATH, language: 'en'
        });
        expect(result.current.runs[3]).toMatchObject({status: 'applied', isApplying: false, text: 'Two, edited'});
    });

    it('keeps the proposal and says why when it could not be applied', async () => {
        const apply = vi.fn(async () => {
            throw new Error('The node is locked');
        });
        const {result} = renderFixes();
        act(() => result.current.start(answering(proposals('One'), {apply}), 0));
        await flush();
        await act(() => result.current.apply(0));

        expect(result.current.runs[0]).toMatchObject({status: 'ready', isApplying: false, applyError: 'The node is locked'});
    });

    it('applies nothing for a fixer with no apply, a target with no proposal, or no run', async () => {
        const {fixer} = deferredFixer();
        const {result} = renderFixes();
        act(() => result.current.start(answering(proposals('Copy me')), 0));
        act(() => result.current.start(fixer, 1));
        await flush();

        await act(() => result.current.apply(0));
        await act(() => result.current.apply(1));
        await act(() => result.current.apply(4));
        expect(result.current.runs[0].status).toBe('ready');
        expect(result.current.runs[1].status).toBe('running');
        expect(result.current.runs[4]).toBeUndefined();
    });

    it('aborts every run under way when the card goes', async () => {
        const {fixer, calls} = deferredFixer();
        const {result, unmount} = renderFixes();
        act(() => result.current.start(fixer, 0));
        act(() => result.current.start(fixer, PAGE));
        await flush();
        unmount();

        expect(calls.map(call => call.context.signal.aborted)).toEqual([true, true]);
    });
});

describe('useFixRuns Generate all', () => {
    it('runs every occurrence that is not applied, three at a time, then offers the proposals of each', async () => {
        const {fixer, calls} = deferredFixer({apply: vi.fn(async () => {})});
        const {result} = renderFixes();
        act(() => result.current.start(answering(proposals('Done'), {apply: vi.fn(async () => {})}), 2));
        await flush();
        await act(() => result.current.apply(2));

        let all;
        act(() => {
            all = result.current.generateAll(fixer);
        });
        await flush();
        expect(calls.map(call => FINDING.items.indexOf(call.context.occurrence))).toEqual([0, 1, 3]);
        expect(result.current.runs[4]).toMatchObject({status: 'waiting', isBulk: true});
        expect(result.current.runs[2].status).toBe('applied');

        await act(async () => calls[1].resolve(proposals('Shop')));
        await flush();
        expect(FINDING.items.indexOf(calls[3].context.occurrence)).toBe(4);
        await act(async () => {
            calls[0].resolve(proposals('Bike'));
            calls[2].resolve({proposals: []});
            calls[3].resolve(proposals('Logo'));
            await all;
        });

        expect(Object.fromEntries(Object.entries(result.current.runs).map(([target, run]) => [target, run.status])))
            .toEqual({0: 'ready', 1: 'ready', 2: 'applied', 3: 'error', 4: 'ready'});
        expect(result.current.runs[0]).toMatchObject({isBulk: true, text: 'Bike'});
    });

    it('stops: the waiting and running occurrences go back to their button, the proposals stay', async () => {
        const {fixer, calls} = deferredFixer();
        const {result} = renderFixes();
        act(() => {
            result.current.generateAll(fixer);
        });
        await flush();
        await act(async () => calls[0].resolve(proposals('Bike')));
        await flush();
        act(() => result.current.cancelAll());
        await flush();

        expect(Object.keys(result.current.runs)).toEqual(['0']);
        expect(calls).toHaveLength(4);
        expect(calls.slice(1).every(call => call.context.signal.aborted)).toBe(true);
    });

    it('applies every proposal, discards the ones left, and hides its summary', async () => {
        const apply = vi.fn(async () => {});
        const {result} = renderFixes();
        await act(() => result.current.generateAll(answering(proposals('Text'), {apply})));
        expect(Object.values(result.current.runs).every(run => run.status === 'ready')).toBe(true);

        act(() => result.current.edit(1, 'Edited'));
        act(() => result.current.cancel(4));
        await act(() => result.current.applyAll());
        expect(apply).toHaveBeenCalledTimes(4);
        expect(apply.mock.calls.map(([call]) => call.proposal.text)).toContain('Edited');

        act(() => result.current.closeAll());
        expect(Object.values(result.current.runs).every(run => run.isBulk === false && run.status === 'applied')).toBe(true);
    });

    it('discards every proposal and keeps what was applied', async () => {
        const apply = vi.fn(async () => {});
        const {result} = renderFixes();
        await act(() => result.current.generateAll(answering(proposals('Text'), {apply})));
        await act(() => result.current.apply(0));
        act(() => result.current.discardAll());

        expect(Object.keys(result.current.runs)).toEqual(['0']);
    });
});

/** What the hook gives the components, with spies for the actions. */
const fixesOf = runs => ({
    runs,
    start: vi.fn(), cancel: vi.fn(), discard: vi.fn(), choose: vi.fn(), edit: vi.fn(), apply: vi.fn(),
    cancelAll: vi.fn(), applyAll: vi.fn(), discardAll: vi.fn(), closeAll: vi.fn()
});
const fixerWith = extra => ({key: 'alt', label: 'acme:fixers.alt.label', run: vi.fn(), ...extra});
const readyRun = extra => ({
    fixer: fixerWith({apply: vi.fn()}), status: 'ready', isBulk: false, chosen: 0, text: 'A red bike', note: null, applyError: null,
    proposals: [{text: 'A red bike', original: 'bike', reason: 'The image shows a red bike'}], ...extra
});
const button = name => screen.getByRole('button', {name});

describe('FixerState', () => {
    const show = (runs, target = 0) => {
        const fixes = fixesOf(runs);
        render(h(FixerState, {fixes, target}));
        return fixes;
    };

    it('shows nothing with no run', () => {
        show({});
        expect(document.body.textContent).toBe('');
    });

    it('shows that an occurrence waits in Generate all', () => {
        show({0: {status: 'waiting'}});
        expect(screen.getByText('common.results.fixers.waiting')).toBeTruthy();
    });

    it('shows a run with Cancel', () => {
        const fixes = show({0: {status: 'running', fixer: fixerWith()}});
        fireEvent.click(button('common.results.fixers.cancel'));
        expect(fixes.cancel).toHaveBeenCalledWith(0);
    });

    it('shows the error of a run with Retry, or that the fixer had nothing to propose', () => {
        const fixer = fixerWith();
        const fixes = show({0: {status: 'error', error: 'quota', fixer}, 1: {status: 'error', error: null, fixer}});
        expect(screen.getByRole('alert').textContent).toContain('common.results.fixers.failed');
        fireEvent.click(button('common.results.fixers.retry'));
        expect(fixes.start).toHaveBeenCalledWith(fixer, 0);

        cleanup();
        show({1: {status: 'error', error: null, fixer}}, 1);
        expect(screen.getByRole('alert').textContent).toContain('common.results.fixers.none');
    });

    it('shows what was applied', () => {
        show({0: {status: 'applied', text: 'A red bike'}});
        expect(screen.getByRole('status').textContent).toContain('A red bike');
    });

    it('shows a proposal with the text it replaces, its reason, and its actions', async () => {
        const writeText = vi.fn(async () => {});
        vi.stubGlobal('navigator', {clipboard: {writeText}});
        const run = readyRun({note: 'Model: small'});
        const fixes = show({0: run});

        expect(screen.getByText('bike').tagName).toBe('DEL');
        expect(screen.getByText('The image shows a red bike')).toBeTruthy();
        expect(screen.getByText('Model: small')).toBeTruthy();
        // A single proposal needs no choice
        expect(screen.queryByRole('radio')).toBeNull();
        fireEvent.change(screen.getByRole('textbox'), {target: {value: 'A bike'}});
        expect(fixes.edit).toHaveBeenCalledWith(0, 'A bike');
        fireEvent.click(button('common.results.fixers.apply'));
        expect(fixes.apply).toHaveBeenCalledWith(0);
        fireEvent.click(button('common.results.fixers.regenerate'));
        expect(fixes.start).toHaveBeenCalledWith(run.fixer, 0);
        fireEvent.click(button('common.results.fixers.discard'));
        expect(fixes.discard).toHaveBeenCalledWith(0);

        await act(async () => fireEvent.click(button('common.results.fixers.copy')));
        expect(writeText).toHaveBeenCalledWith('A red bike');
        expect(button('common.results.fixers.copied')).toBeTruthy();
        vi.unstubAllGlobals();
    });

    it('keeps Copy as it was when the browser refuses to copy', async () => {
        vi.stubGlobal('navigator', {clipboard: {writeText: vi.fn(async () => {
            throw new Error('NotAllowedError');
        })}});
        show({0: readyRun()});
        await act(async () => fireEvent.click(button('common.results.fixers.copy')));

        expect(button('common.results.fixers.copy')).toBeTruthy();
        vi.unstubAllGlobals();
    });

    it('offers a choice between several proposals', () => {
        const fixes = show({0: readyRun({proposals: [{text: 'One'}, {text: 'Two'}]})});
        const radios = screen.getAllByRole('radio');

        expect(radios.map(radio => radio.checked)).toEqual([true, false]);
        fireEvent.click(radios[1]);
        expect(fixes.choose).toHaveBeenCalledWith(0, 1);
    });

    it('cannot apply an empty text, a proposal being applied, or with a fixer that only proposes', () => {
        show({0: readyRun({text: '  '})});
        expect(button('common.results.fixers.apply').disabled).toBe(true);
        cleanup();
        show({0: readyRun({isApplying: true})});
        expect(button('common.results.fixers.apply').disabled).toBe(true);
        cleanup();
        show({0: readyRun({fixer: fixerWith()})});
        expect(screen.queryByRole('button', {name: 'common.results.fixers.apply'})).toBeNull();
    });

    it('says why a proposal could not be applied', () => {
        show({0: readyRun({applyError: 'locked'})});
        expect(screen.getByRole('alert').textContent).toContain('common.results.fixers.applyFailed');
    });

    it('shows a proposal of Generate all as one field, with Regenerate and Discard', () => {
        const run = readyRun({isBulk: true});
        const fixes = show({0: run});

        fireEvent.change(screen.getByRole('textbox'), {target: {value: 'Shorter'}});
        expect(fixes.edit).toHaveBeenCalledWith(0, 'Shorter');
        fireEvent.click(screen.getByLabelText('common.results.fixers.regenerate'));
        expect(fixes.start).toHaveBeenCalledWith(run.fixer, 0);
        fireEvent.click(screen.getByLabelText('common.results.fixers.discard'));
        expect(fixes.discard).toHaveBeenCalledWith(0);
    });
});

describe('FixAllBar', () => {
    const KEY = 'common.results.fixers.all';
    const show = runs => {
        const fixes = fixesOf(runs);
        const view = render(h(FixAllBar, {fixes}));
        return {fixes, bar: () => view.container.querySelector('[data-fix-all-bar]')};
    };
    const bulk = (status, extra) => ({status, isBulk: true, fixer: fixerWith({apply: vi.fn()}), ...extra});

    it('shows nothing outside Generate all', () => {
        const {bar} = show({0: readyRun()});
        expect(bar()).toBeNull();
    });

    it('shows the progress with Cancel all while occurrences wait or run', () => {
        const {fixes, bar} = show({0: bulk('running'), 1: bulk('waiting'), 2: bulk('ready')});

        expect(bar().dataset.fixAllBar).toBe('running');
        fireEvent.click(button(`${KEY}.cancel`));
        expect(fixes.cancelAll).toHaveBeenCalled();
    });

    it('asks to confirm Apply all on the same line, and Back returns', () => {
        const {fixes, bar} = show({0: bulk('ready'), 1: bulk('ready'), 2: bulk('error')});
        expect(bar().dataset.fixAllBar).toBe('ready');
        expect(bar().textContent).toContain(`${KEY}.errors`);

        fireEvent.click(button(`${KEY}.apply`));
        expect(fixes.applyAll).not.toHaveBeenCalled();
        expect(bar().textContent).toContain(`${KEY}.confirm`);
        fireEvent.click(button(`${KEY}.back`));
        expect(bar().textContent).toContain(`${KEY}.ready`);

        fireEvent.click(button(`${KEY}.apply`));
        fireEvent.click(button(`${KEY}.apply`));
        expect(fixes.applyAll).toHaveBeenCalledTimes(1);
        expect(bar().textContent).not.toContain(`${KEY}.confirm`);
    });

    it('offers Discard all, and no Apply all for proposals that a fixer only proposes', () => {
        const {fixes} = show({0: bulk('ready', {fixer: fixerWith()})});

        expect(screen.queryByRole('button', {name: `${KEY}.apply`})).toBeNull();
        fireEvent.click(button(`${KEY}.discard`));
        expect(fixes.discardAll).toHaveBeenCalled();
    });

    it('says what was applied, and what failed, with Close', () => {
        const {fixes, bar} = show({0: bulk('applied'), 1: bulk('error')});

        expect(bar().dataset.fixAllBar).toBe('done');
        expect(bar().textContent).toContain(`${KEY}.done`);
        expect(bar().textContent).toContain(`${KEY}.nextAudit`);
        expect(bar().textContent).toContain(`${KEY}.errors`);
        fireEvent.click(screen.getByLabelText(`${KEY}.close`));
        expect(fixes.closeAll).toHaveBeenCalled();
    });

    it('says that every occurrence failed', () => {
        const {bar} = show({0: bulk('error'), 1: bulk('error')});

        expect(bar().textContent).toBe(`${KEY}.errors`);
    });
});

describe('FixerButton', () => {
    it('is labelled by the translation of the label of its fixer, and runs it', () => {
        const onRun = vi.fn();
        render(h(FixerButton, {fixer: fixerWith(), onRun, isOnMenu: true}));
        fireEvent.click(button('acme:fixers.alt.label'));

        expect(onRun).toHaveBeenCalled();
        expect(document.querySelector('[data-fixer="alt"]')).not.toBeNull();
    });
});
