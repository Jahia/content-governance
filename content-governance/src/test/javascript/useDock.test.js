// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {act, renderHook} from '@testing-library/react';
import {useDock} from '../../javascript/drawer/useDock.js';

const STORAGE_KEY = 'content-governance:panelWidth';

// jsdom lays nothing out: each element answers the box a test gives it.
const boxOf = (el, {left = 0, top = 0, right = 0, bottom = 0}) => {
    el.getBoundingClientRect = () => ({left, top, right, bottom, width: right - left, height: bottom - top});
};

// jsdom has no ResizeObserver: this one records what it observes, and a test calls it back.
const observers = [];
class FakeResizeObserver {
    constructor(callback) {
        this.callback = callback;
        this.observed = new Set();
        observers.push(this);
    }

    observe(el) {
        this.observed.add(el);
    }

    unobserve(el) {
        this.observed.delete(el);
    }

    disconnect() {
        this.observed.clear();
    }
}

/**
 * jContent's content area, 1200 px wide inside a padding of 10 px, with a page header above Page Builder's
 * frame, or with the content list when there is no frame.
 */
function jContent({pageBuilder = true, width = 1220} = {}) {
    document.body.innerHTML = `
        <main><div class="moonstone-layoutContent" style="padding: 10px">
            <div id="page-header"></div>
            ${pageBuilder ? '<div id="frame-wrapper" style="margin-right: 0px"><iframe id="page-builder-frame-1"></iframe></div>' : '<div id="content-list"></div>'}
        </div></main>
        <aside id="panel"></aside>`;
    const area = document.querySelector('.moonstone-layoutContent');
    boxOf(area, {left: 200, top: 100, right: 200 + width, bottom: 900});
    const anchor = pageBuilder ? document.querySelector('#frame-wrapper') : document.querySelector('#content-list');
    boxOf(anchor, {left: 210, top: 150, right: 190 + width, bottom: 890});
    const panel = document.querySelector('#panel');
    return {area, anchor, panel, panelRef: {current: panel}};
}

const geometry = panel => ({left: panel.style.left, top: panel.style.top, width: panel.style.width, height: panel.style.height});

beforeEach(() => {
    vi.useFakeTimers();
    observers.length = 0;
    vi.stubGlobal('ResizeObserver', FakeResizeObserver);
    globalThis.localStorage.clear();
});

afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    document.body.innerHTML = '';
    document.body.className = '';
});

describe('useDock placement', () => {
    it('docks the panel beside the page under the header, and makes room for it beside the frame', () => {
        const {panel, panelRef, anchor} = jContent();
        renderHook(() => useDock(panelRef));

        // 1200 px between the paddings: 45% is less than the default of 600 px
        expect(geometry(panel)).toEqual({left: '810px', top: '150px', width: '600px', height: '740px'});
        expect(anchor.style.getPropertyValue('margin-right')).toBe('616px');
        expect(anchor.style.getPropertyPriority('margin-right')).toBe('important');
    });

    it('takes 45% of a wide area', () => {
        const {panel, panelRef} = jContent({width: 2020});
        renderHook(() => useDock(panelRef));

        expect(panel.style.width).toBe('900px');
    });

    it('makes room beside the content list when Page Builder is not shown', () => {
        const {panel, panelRef, anchor} = jContent({pageBuilder: false});
        renderHook(() => useDock(panelRef));

        expect(anchor.id).toBe('content-list');
        expect(anchor.style.getPropertyValue('margin-right')).toBe('616px');
        expect(panel.style.top).toBe('150px');
    });

    it('covers a page too narrow to work in beside it, instead of docking', () => {
        const {panel, panelRef, anchor} = jContent({width: 820});
        renderHook(() => useDock(panelRef));

        expect(anchor.style.getPropertyValue('margin-right')).toBe('0px');
        expect(geometry(panel)).toMatchObject({left: '410px', width: '600px'});
    });

    it('opens at the width the editor left, within what the page allows', () => {
        globalThis.localStorage.setItem(STORAGE_KEY, '700');
        const wide = jContent();
        renderHook(() => useDock(wide.panelRef));
        expect(wide.panel.style.width).toBe('700px');

        globalThis.localStorage.setItem(STORAGE_KEY, '5000');
        const capped = jContent();
        renderHook(() => useDock(capped.panelRef));
        // 1200 px less the gap and the narrowest page under edit
        expect(capped.panel.style.width).toBe('824px');

        globalThis.localStorage.setItem(STORAGE_KEY, '100');
        const floored = jContent();
        renderHook(() => useDock(floored.panelRef));
        expect(floored.panel.style.width).toBe('480px');
    });

    it('ignores a remembered width that is not a number, or a storage that cannot be read', () => {
        globalThis.localStorage.setItem(STORAGE_KEY, 'wide');
        const first = jContent();
        renderHook(() => useDock(first.panelRef));
        expect(first.panel.style.width).toBe('600px');

        vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
            throw new Error('SecurityError');
        });
        const second = jContent();
        renderHook(() => useDock(second.panelRef));
        expect(second.panel.style.width).toBe('600px');
    });

    it('leaves the panel alone outside jContent', () => {
        document.body.innerHTML = '<aside id="panel"></aside>';
        const panel = document.querySelector('#panel');
        renderHook(() => useDock({current: panel}));

        expect(panel.getAttribute('style')).toBeNull();
    });

    it('gives the page its own margin back when the drawer closes, and stops observing', () => {
        const {panelRef, anchor} = jContent();
        anchor.style.setProperty('margin-right', '8px', 'important');
        const {unmount} = renderHook(() => useDock(panelRef));
        document.body.classList.add('content-governance-resizing');
        unmount();

        expect(anchor.style.getPropertyValue('margin-right')).toBe('8px');
        expect(anchor.style.getPropertyPriority('margin-right')).toBe('important');
        expect(observers[0].observed.size).toBe(0);
        expect(document.body.classList.contains('content-governance-resizing')).toBe(false);
    });

    it('removes the margin it added from a page that had none', () => {
        const {panelRef} = jContent({pageBuilder: false});
        const list = document.querySelector('#content-list');
        const {unmount} = renderHook(() => useDock(panelRef));
        unmount();

        expect(list.getAttribute('style')).toBe('');
    });
});

describe('useDock follows jContent', () => {
    it('places the panel again, once per frame, when the window or the area changes size', () => {
        const {area, panel, panelRef} = jContent();
        renderHook(() => useDock(panelRef));
        boxOf(area, {left: 200, top: 100, right: 2220, bottom: 900});

        globalThis.dispatchEvent(new Event('resize'));
        observers[0].callback();
        expect(panel.style.width).toBe('600px');
        vi.advanceTimersToNextFrame();

        expect(panel.style.width).toBe('900px');
        expect(observers[0].observed.has(area)).toBe(true);
    });

    it('follows Page Builder when it replaces the content list, and frees the list', async () => {
        const {area, panelRef} = jContent({pageBuilder: false});
        const list = document.querySelector('#content-list');
        renderHook(() => useDock(panelRef));

        const wrapper = document.createElement('div');
        wrapper.innerHTML = '<iframe id="page-builder-frame-1"></iframe>';
        boxOf(wrapper, {left: 210, top: 120, right: 1410, bottom: 890});
        area.replaceChild(wrapper, list);
        // The mutation observer answers in a microtask, then waits for the next frame
        await Promise.resolve();
        vi.advanceTimersToNextFrame();

        expect(wrapper.style.getPropertyValue('margin-right')).toBe('616px');
        expect(list.style.getPropertyValue('margin-right')).toBe('');
        expect(panelRef.current.style.top).toBe('120px');
        expect(observers[0].observed.has(list)).toBe(false);
        expect(observers[0].observed.has(wrapper)).toBe(true);
    });

    it('stops following the window when the drawer closes', () => {
        const {panel, panelRef, area} = jContent();
        const {unmount} = renderHook(() => useDock(panelRef));
        unmount();
        boxOf(area, {left: 200, top: 100, right: 2220, bottom: 900});
        globalThis.dispatchEvent(new Event('resize'));
        vi.advanceTimersToNextFrame();

        expect(panel.style.width).toBe('600px');
    });
});

describe('useDock resize handle', () => {
    const pointer = (handle, overrides = {}) => ({button: 0, pointerId: 7, currentTarget: handle, preventDefault: vi.fn(), ...overrides});

    it('resizes with the keyboard, by 16 px or 64 px with Shift, and remembers the width', () => {
        const {panel, panelRef} = jContent();
        const {result} = renderHook(() => useDock(panelRef));
        boxOf(panel, {left: 810, right: 1410});
        const preventDefault = vi.fn();

        act(() => result.current.onKeyDown({key: 'ArrowLeft', shiftKey: false, preventDefault}));
        expect(panel.style.width).toBe('616px');
        expect(globalThis.localStorage.getItem(STORAGE_KEY)).toBe('616');
        expect(preventDefault).toHaveBeenCalled();

        act(() => result.current.onKeyDown({key: 'ArrowRight', shiftKey: true, preventDefault}));
        expect(panel.style.width).toBe('536px');
        expect(globalThis.localStorage.getItem(STORAGE_KEY)).toBe('536');
    });

    it('leaves other keys to the page', () => {
        const {panel, panelRef} = jContent();
        const {result} = renderHook(() => useDock(panelRef));
        boxOf(panel, {left: 810, right: 1410});
        const preventDefault = vi.fn();
        result.current.onKeyDown({key: 'Enter', shiftKey: false, preventDefault});

        expect(preventDefault).not.toHaveBeenCalled();
        expect(globalThis.localStorage.getItem(STORAGE_KEY)).toBeNull();
    });

    it('remembers the width the layout allowed, never a width past a limit', () => {
        const {panel, panelRef} = jContent();
        const {result} = renderHook(() => useDock(panelRef));
        boxOf(panel, {left: 810, right: 1410});
        act(() => result.current.onKeyDown({key: 'ArrowLeft', shiftKey: true, preventDefault: vi.fn()}));
        boxOf(panel, {left: 600, right: 1410});
        for (let i = 0; i < 10; i++) {
            result.current.onKeyDown({key: 'ArrowLeft', shiftKey: true, preventDefault: vi.fn()});
        }

        expect(globalThis.localStorage.getItem(STORAGE_KEY)).toBe('824');
    });

    it('resizes with a drag on the left edge, over the frame of the page, and remembers the width on release', () => {
        const {panel, panelRef} = jContent();
        const {result} = renderHook(() => useDock(panelRef));
        boxOf(panel, {left: 810, right: 1410});
        const handle = document.createElement('button');
        handle.setPointerCapture = vi.fn();
        const down = pointer(handle);
        result.current.onPointerDown(down);

        expect(down.preventDefault).toHaveBeenCalled();
        expect(handle.setPointerCapture).toHaveBeenCalledWith(7);
        expect(document.body.classList.contains('content-governance-resizing')).toBe(true);

        handle.dispatchEvent(new MouseEvent('pointermove', {clientX: 710}));
        expect(panel.style.width).toBe('700px');
        expect(globalThis.localStorage.getItem(STORAGE_KEY)).toBeNull();

        handle.dispatchEvent(new MouseEvent('pointermove', {clientX: 100}));
        expect(panel.style.width).toBe('824px');
        handle.dispatchEvent(new MouseEvent('pointerup'));

        expect(globalThis.localStorage.getItem(STORAGE_KEY)).toBe('824');
        expect(document.body.classList.contains('content-governance-resizing')).toBe(false);
        // The drag ended: a move no longer resizes
        handle.dispatchEvent(new MouseEvent('pointermove', {clientX: 710}));
        expect(panel.style.width).toBe('824px');
    });

    it('ends a drag that the browser cancels', () => {
        const {panel, panelRef} = jContent();
        const {result} = renderHook(() => useDock(panelRef));
        boxOf(panel, {left: 810, right: 1410});
        const handle = document.createElement('button');
        result.current.onPointerDown(pointer(handle));
        handle.dispatchEvent(new MouseEvent('pointercancel'));

        expect(document.body.classList.contains('content-governance-resizing')).toBe(false);
        // A press with no move changes nothing the editor sees: the next drawer opens at the default width
        const next = jContent();
        renderHook(() => useDock(next.panelRef));
        expect(next.panel.style.width).toBe('600px');
    });

    it('ignores a button other than the main one', () => {
        const {panelRef} = jContent();
        const {result} = renderHook(() => useDock(panelRef));
        const handle = document.createElement('button');
        const down = pointer(handle, {button: 2});
        result.current.onPointerDown(down);

        expect(down.preventDefault).not.toHaveBeenCalled();
        expect(document.body.classList.contains('content-governance-resizing')).toBe(false);
    });

    it('keeps resizing when the width cannot be remembered', () => {
        vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
            throw new Error('QuotaExceededError');
        });
        const {panel, panelRef} = jContent();
        const {result} = renderHook(() => useDock(panelRef));
        boxOf(panel, {left: 810, right: 1410});
        act(() => result.current.onKeyDown({key: 'ArrowLeft', shiftKey: false, preventDefault: vi.fn()}));

        expect(panel.style.width).toBe('616px');
    });

    it('keeps the width asked for outside jContent, where nothing limits it', () => {
        document.body.innerHTML = '<aside id="panel"></aside>';
        const panel = document.querySelector('#panel');
        boxOf(panel, {left: 0, right: 500});
        const {result} = renderHook(() => useDock({current: panel}));
        result.current.onKeyDown({key: 'ArrowLeft', shiftKey: false, preventDefault: vi.fn()});

        expect(globalThis.localStorage.getItem(STORAGE_KEY)).toBe('516');
    });
});
