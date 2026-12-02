// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {measureVitals, runWebVitals} from '../../javascript/checks/webVitals.js';

const NAV = {responseStart: 120, domContentLoadedEventEnd: 800, loadEventEnd: 1500, transferSize: 10_000};

/**
 * A PerformanceObserver of the frame that gives the buffered entries of each type at once, as Chrome does,
 * and remembers whether it was disconnected.
 */
function observerOf(entriesByType, observers) {
    return class {
        constructor(callback) {
            this.callback = callback;
            this.disconnected = false;
            observers.push(this);
        }

        observe({type, buffered}) {
            this.type = type;
            this.buffered = buffered;
            this.callback({getEntries: () => entriesByType[type] || []});
        }

        disconnect() {
            this.disconnected = true;
        }
    };
}

/** The window of a preview of 1000 by 800 pixels. */
function previewWindow({nav = NAV, resources = [], entries = {}, observers = []} = {}) {
    return {
        innerWidth: 1000,
        innerHeight: 800,
        location: {origin: 'https://jahia.example'},
        URL,
        PerformanceObserver: observerOf(entries, observers),
        performance: {
            getEntriesByName: () => [],
            getEntriesByType: type => {
                if (type === 'navigation') {
                    return nav ? [nav] : [];
                }
                return type === 'resource' ? resources : [];
            }
        }
    };
}

function previewDocument(html = '') {
    const doc = document.implementation.createHTMLDocument('preview');
    doc.body.innerHTML = html;
    return doc;
}

/** Places an image of jsdom, which lays nothing out. */
const place = (img, rect) => {
    img.getBoundingClientRect = () => ({left: 0, top: 0, width: 0, height: 0, ...rect, bottom: (rect.top || 0) + (rect.height || 0)});
};

/** Measures, letting the observers watch for their whole window. */
async function measure(win, doc) {
    const measuring = measureVitals(win, doc);
    await vi.advanceTimersByTimeAsync(700);
    return measuring;
}

describe('measureVitals', () => {
    beforeEach(() => vi.useFakeTimers());
    afterEach(() => vi.useRealTimers());

    it('reads the timings of the navigation and the last LCP entry, and adds the shifts the user did not cause', async () => {
        const observers = [];
        const win = previewWindow({
            observers,
            entries: {
                'largest-contentful-paint': [{renderTime: 900}, {renderTime: 0, loadTime: 1100}],
                'layout-shift': [{value: 0.05, hadRecentInput: false}, {value: 0.5, hadRecentInput: true}, {value: 0.1, hadRecentInput: false}]
            }
        });
        const {metrics} = await measure(win, previewDocument());
        expect(metrics).toEqual({ttfb: 120, dcl: 800, load: 1500, lcp: 1100, lcpApprox: false, cls: expect.closeTo(0.15, 5), inp: null});
        // The observers read the buffered entries, and stop watching after their window
        expect(observers.map(observer => [observer.type, observer.buffered, observer.disconnected])).toEqual([
            ['largest-contentful-paint', true, true], ['layout-shift', true, true]
        ]);
    });

    it('waits 700 ms for the entries before it answers', async () => {
        let done = false;
        measureVitals(previewWindow(), previewDocument()).then(() => {
            done = true;
        });
        await vi.advanceTimersByTimeAsync(699);
        expect(done).toBe(false);
        await vi.advanceTimersByTimeAsync(1);
        expect(done).toBe(true);
    });

    it('approximates the LCP of a frame by the largest image of the first screen, as Chrome gives a frame no LCP entry', async () => {
        const doc = previewDocument(`<img id="small" src="https://jahia.example/small.png">
            <img id="large" src="https://jahia.example/large.png">
            <img id="below" src="https://jahia.example/below.png">
            <img id="hidden" src="https://jahia.example/hidden.png">`);
        place(doc.getElementById('small'), {width: 100, height: 100});
        place(doc.getElementById('large'), {width: 2000, height: 300, top: 100});
        place(doc.getElementById('below'), {width: 5000, height: 5000, top: 800});
        place(doc.getElementById('hidden'), {width: 0, height: 500});
        const win = previewWindow({
            resources: [{name: 'https://jahia.example/small.png', startTime: 1, responseEnd: 400},
                {name: 'https://jahia.example/large.png', startTime: 1, responseEnd: 650},
                {name: 'https://jahia.example/below.png', startTime: 1, responseEnd: 2000}]
        });
        const {metrics} = await measure(win, doc);
        expect(metrics.lcp).toBe(650);
        expect(metrics.lcpApprox).toBe(true);
    });

    it('falls back to DOMContentLoaded when no image of the first screen was loaded as a resource', async () => {
        const doc = previewDocument('<img id="inline" src="data:image/png;base64,AAAA">');
        place(doc.getElementById('inline'), {width: 100, height: 100});
        const {metrics} = await measure(previewWindow(), doc);
        expect(metrics.lcp).toBe(800);
        expect(metrics.lcpApprox).toBe(true);
    });

    it('gives no LCP and no timings when the frame has no navigation entry', async () => {
        const {metrics} = await measure(previewWindow({nav: null}), previewDocument());
        expect(metrics).toMatchObject({ttfb: null, dcl: null, load: null, lcp: null, lcpApprox: false, cls: 0});
    });

    it('measures no entry, rather than failing, in a browser without these observers', async () => {
        const win = previewWindow();
        win.PerformanceObserver = class {
            observe() {
                throw new TypeError('entryTypes not supported');
            }
        };
        const {metrics} = await measure(win, previewDocument());
        expect(metrics.cls).toBe(0);
        expect(metrics.lcpApprox).toBe(true);
    });

    it('still answers when the frame is gone before the observer is disconnected', async () => {
        const win = previewWindow();
        win.PerformanceObserver = class {
            observe() {}

            disconnect() {
                throw new Error('the frame is detached');
            }
        };
        await expect(measure(win, previewDocument())).resolves.toHaveProperty('metrics.cls', 0);
    });

    it('gives the figures of what the page loaded for the Web Vitals tab', async () => {
        const doc = previewDocument('<img src="https://jahia.example/a.png"><img src="https://jahia.example/b.png" width="1" height="1">');
        const win = previewWindow({resources: [{name: 'https://cdn.example/lib.js', initiatorType: 'script', startTime: 1, transferSize: 5000}]});
        const {diagnostics} = await measure(win, doc);
        expect(diagnostics).toMatchObject({
            requests: 2,
            totalBytes: 15_000,
            byType: {script: 1},
            images: 2,
            missingDims: 1,
            oversized: 0,
            thirdParty: 1
        });
        expect(diagnostics.largest).toEqual([{name: 'lib.js', url: 'https://cdn.example/lib.js', bytes: 5000, type: 'script'}]);
        expect(diagnostics.domNodes).toBeGreaterThan(0);
    });
});

describe('runWebVitals', () => {
    beforeEach(() => vi.useFakeTimers());
    afterEach(() => vi.useRealTimers());

    it('passes every rule it is given, with the figures as its values and never a finding', async () => {
        const running = runWebVitals({document: previewDocument(), window: previewWindow(), rules: [{id: 'ecodesign.webVitals'}, {id: 'custom.vitals'}]});
        await vi.advanceTimersByTimeAsync(700);
        const results = await running;
        expect(results.map(result => [result.ruleId, result.passed, result.findings])).toEqual([
            ['ecodesign.webVitals', true, []], ['custom.vitals', true, []]
        ]);
        expect(results[0].values).toHaveProperty('metrics.ttfb', 120);
        expect(results[0].values).toHaveProperty('diagnostics.requests', 1);
    });
});
