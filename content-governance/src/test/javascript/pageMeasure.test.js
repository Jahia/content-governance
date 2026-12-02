// @vitest-environment jsdom
import {describe, expect, it, vi} from 'vitest';
import {imageFinding, measurePage, shortName, sizeOf} from '../../javascript/checks/pageMeasure.js';
import {CHECKS_MARK} from '../../javascript/drawer/entries.js';

/** A resource of the timeline of the preview. */
const resource = (name, fields = {}) => ({name, initiatorType: 'img', startTime: 10, transferSize: 1000, ...fields});

/** The window of a preview whose timeline holds a navigation, some resources and the marks of the drawer. */
function previewWindow({nav = null, resources = [], marks = [], innerHeight = 800} = {}) {
    return {
        innerHeight,
        location: {origin: 'https://jahia.example'},
        URL,
        performance: {
            getEntriesByName: vi.fn(name => (name === CHECKS_MARK ? marks : [])),
            getEntriesByType: vi.fn(type => {
                if (type === 'navigation') {
                    return nav ? [nav] : [];
                }
                return type === 'resource' ? resources : [];
            })
        }
    };
}

/** A fresh preview document: the measure is kept per document, so each case needs its own. */
function previewDocument(html) {
    const doc = document.implementation.createHTMLDocument('preview');
    doc.body.innerHTML = html;
    return doc;
}

/** Gives an image of jsdom, which lays nothing out, a place on the screen and natural and shown widths. */
function placeImage(img, {top = 0, naturalWidth = 0, clientWidth = 0} = {}) {
    img.getBoundingClientRect = () => ({top, bottom: top + 100, left: 0, right: 100, width: 100, height: 100});
    Object.defineProperty(img, 'naturalWidth', {value: naturalWidth});
    Object.defineProperty(img, 'clientWidth', {value: clientWidth});
}

describe('sizeOf', () => {
    it('reads the encoded size of a resource that came from the HTTP cache', () => {
        expect(sizeOf({transferSize: 500, encodedBodySize: 400})).toBe(500);
        expect(sizeOf({transferSize: 0, encodedBodySize: 400})).toBe(400);
        expect(sizeOf({})).toBe(0);
    });
});

describe('shortName', () => {
    it('names an address by its last segment, without query nor fragment', () => {
        expect(shortName('https://example.com/js/app.js?v=2')).toBe('app.js');
        expect(shortName('https://example.com/css/site.css#top')).toBe('site.css');
        expect(shortName('https://example.com/fonts/')).toBe('fonts');
    });

    it('names an inline image by its media type, never by its content', () => {
        expect(shortName('data:image/png;base64,iVBORw0KGgo=')).toBe('data:image/png');
        expect(shortName('data:image/svg+xml,<svg/>')).toBe('data:image/svg+xml');
    });
});

describe('imageFinding', () => {
    it('gives the address of an image and its locator in the preview', () => {
        const doc = previewDocument('<main><img id="hero" src="https://cdn.example/hero.jpg?w=800"></main>');
        expect(imageFinding(doc.getElementById('hero'))).toEqual({text: 'hero.jpg', locator: '#hero'});
    });
});

describe('measurePage', () => {
    it('sums the weight and the requests of the page, the document included', () => {
        const win = previewWindow({
            nav: {transferSize: 2000},
            resources: [resource('https://jahia.example/a.js', {initiatorType: 'script', transferSize: 3000}),
                resource('https://jahia.example/b.css', {initiatorType: 'link', transferSize: 0, encodedBodySize: 500}),
                resource('https://jahia.example/c.json', {initiatorType: undefined})]
        });
        const page = measurePage(win, previewDocument('<p>Hello</p>'));
        expect(page.totalBytes).toBe(2000 + 3000 + 500 + 1000);
        expect(page.requests).toBe(4);
        expect(page.byType).toEqual({script: 1, link: 1, other: 1});
        expect(page.largest.map(entry => [entry.name, entry.bytes, entry.type])).toEqual([
            ['a.js', 3000, 'script'], ['c.json', 1000, 'other'], ['b.css', 500, 'link']
        ]);
    });

    it('counts a page with no navigation entry by its resources alone', () => {
        const page = measurePage(previewWindow({resources: [resource('https://jahia.example/a.png')]}), previewDocument(''));
        expect(page.nav).toBeNull();
        expect(page.totalBytes).toBe(1000);
    });

    it('leaves out what a check loaded after the drawer marked the start of the checks, such as axe-core', () => {
        const win = previewWindow({
            marks: [{startTime: 50}, {startTime: 100}],
            resources: [resource('https://jahia.example/page.js', {startTime: 90}),
                resource('https://jahia.example/modules/content-governance/javascript/apps/axe.min.js', {startTime: 120})]
        });
        const page = measurePage(win, previewDocument(''));
        expect(page.resources.map(entry => shortName(entry.name))).toEqual(['page.js']);
    });

    it('keeps the five heaviest resources only', () => {
        const resources = [1, 2, 3, 4, 5, 6, 7].map(n => resource(`https://jahia.example/${n}.js`, {transferSize: n * 100}));
        const page = measurePage(previewWindow({resources}), previewDocument(''));
        expect(page.largest.map(entry => entry.name)).toEqual(['7.js', '6.js', '5.js', '4.js', '3.js']);
    });

    it('finds the images without size, too large for their box, or loaded eagerly below the first screen', () => {
        const doc = previewDocument(`
            <img id="sized" src="https://jahia.example/a.webp" width="10" height="10">
            <img id="noHeight" src="https://jahia.example/b.webp" width="10">
            <img id="big" src="https://jahia.example/c.webp" width="10" height="10">
            <img id="lazy" src="https://jahia.example/d.webp" width="10" height="10" loading="LAZY">
            <img id="eager" src="https://jahia.example/e.webp" width="10" height="10">`);
        const byId = id => doc.getElementById(id);
        placeImage(byId('sized'), {naturalWidth: 200, clientWidth: 100});
        placeImage(byId('noHeight'));
        placeImage(byId('big'), {naturalWidth: 201, clientWidth: 100});
        placeImage(byId('lazy'), {top: 800});
        placeImage(byId('eager'), {top: 900});
        const page = measurePage(previewWindow(), doc);
        const ids = list => list.map(img => img.id);
        expect(page.images).toHaveLength(5);
        expect(ids(page.missingDims)).toEqual(['noHeight']);
        expect(ids(page.oversized)).toEqual(['big']);
        expect(ids(page.belowFold)).toEqual(['lazy', 'eager']);
        expect(ids(page.belowFoldEager)).toEqual(['eager']);
    });

    it('takes a first screen of 800 pixels when the frame gives no height', () => {
        const doc = previewDocument('<img id="low" src="x.png">');
        placeImage(doc.getElementById('low'), {top: 800});
        expect(measurePage(previewWindow({innerHeight: 0}), doc).belowFold).toHaveLength(1);
    });

    it('lists the media that play on their own, the fonts not in woff2, and the heavy images of an old format', () => {
        const doc = previewDocument(`<video autoplay></video><audio autoplay></audio><video></video>
            <img id="photo" src="https://jahia.example/photo.JPG?v=1">`);
        const win = previewWindow({
            resources: [
                resource('https://jahia.example/font.woff2', {initiatorType: 'css'}),
                resource('https://jahia.example/font.ttf?v=3', {initiatorType: 'css'}),
                resource('https://jahia.example/photo.JPG?v=1', {transferSize: 40_000}),
                resource('https://jahia.example/icon.png', {transferSize: 30_000}),
                resource('https://jahia.example/orphan.gif', {transferSize: 50_000})
            ]
        });
        const page = measurePage(win, doc);
        expect(page.autoplay).toHaveLength(2);
        expect(page.fonts.map(entry => shortName(entry.name))).toEqual(['font.woff2', 'font.ttf']);
        expect(page.legacyFonts.map(entry => shortName(entry.name))).toEqual(['font.ttf']);
        // An image of 30 000 bytes or less is not worth converting; an image that no element shows has no element
        expect(page.legacyImages.map(({entry, img}) => [shortName(entry.name), img?.id ?? null])).toEqual([
            ['photo.JPG', 'photo'], ['orphan.gif', null]
        ]);
    });

    it('lists each other origin the page loads from once, and skips an address that does not parse', () => {
        const win = previewWindow({
            resources: [
                resource('https://jahia.example/own.js'),
                resource('https://cdn.example/a.js'),
                resource('https://cdn.example/b.js'),
                resource('https://fonts.example/f.woff2'),
                resource('not an address')
            ]
        });
        expect(measurePage(win, previewDocument('')).thirdParty).toEqual(['https://cdn.example', 'https://fonts.example']);
    });

    it('counts the elements of the document', () => {
        const doc = previewDocument('<div><p>a</p><p>b</p></div>');
        // html, head, title, body, div and two p
        expect(measurePage(previewWindow(), doc).domNodes).toBe(7);
    });

    it('measures a document once, so every check of one audit reads the same figures', () => {
        const win = previewWindow();
        const doc = previewDocument('');
        const first = measurePage(win, doc);
        expect(measurePage(win, doc)).toBe(first);
        expect(win.performance.getEntriesByType).toHaveBeenCalledTimes(2);
        expect(measurePage(win, previewDocument(''))).not.toBe(first);
    });
});
