// @vitest-environment jsdom
import {afterEach, describe, expect, it} from 'vitest';
import {findByText, findEditFrameDocument, locateInFrame, normalize} from '../../javascript/audit/editFrame.js';

/** A document of its own, as the preview and Page Builder's frame each render the page. */
function pageDocument(html) {
    const doc = document.implementation.createHTMLDocument('page');
    doc.body.innerHTML = html;
    return doc;
}

/** Page Builder's active frame, whose document is `doc` (or whose read throws, as across origins). */
function addEditFrame(contentDocument) {
    const frame = document.createElement('iframe');
    frame.dataset.selRole = 'page-builder-frame-active';
    Object.defineProperty(frame, 'contentDocument', typeof contentDocument === 'function'
        ? {get: contentDocument}
        : {value: contentDocument});
    document.body.append(frame);
    return frame;
}

const frameDocument = (pathname, body = {}) => ({body, location: {pathname}});

describe('findEditFrameDocument', () => {
    afterEach(() => {
        document.body.innerHTML = '';
    });

    it('answers the document of Page Builder when it shows the page in the language', () => {
        const doc = frameDocument('/jahia/cms/editframe/default/en/sites/digitall/home/about.html');
        addEditFrame(doc);
        expect(findEditFrameDocument('/sites/digitall/home/about', 'en')).toBe(doc);
    });

    it('reads the address of the frame decoded, as a page name may hold a space or an accent', () => {
        const doc = frameDocument('/cms/editframe/default/fr/sites/digitall/home/%C3%A9t%C3%A9%20promo.html');
        addEditFrame(doc);
        expect(findEditFrameDocument('/sites/digitall/home/été promo', 'fr')).toBe(doc);
    });

    it('answers null on another page, in another language, or outside Page Builder', () => {
        expect(findEditFrameDocument('/sites/digitall/home', 'en')).toBeNull();
        addEditFrame(frameDocument('/cms/editframe/default/en/sites/digitall/home.html'));
        expect(findEditFrameDocument('/sites/digitall/home', 'fr')).toBeNull();
        expect(findEditFrameDocument('/sites/digitall/home/about', 'en')).toBeNull();
        // A page whose path ends like the audited one is another page
        expect(findEditFrameDocument('/digitall/home', 'en')).toBeNull();
    });

    it('answers null when the frame has no document yet, or a document with no body', () => {
        addEditFrame(null);
        expect(findEditFrameDocument('/sites/digitall/home', 'en')).toBeNull();
        document.body.innerHTML = '';
        addEditFrame({body: null, location: {pathname: '/cms/editframe/default/en/sites/digitall/home.html'}});
        expect(findEditFrameDocument('/sites/digitall/home', 'en')).toBeNull();
    });

    it('answers null rather than failing when the frame cannot be read, or its address does not decode', () => {
        addEditFrame(() => {
            throw new DOMException('Blocked a frame with origin', 'SecurityError');
        });
        expect(findEditFrameDocument('/sites/digitall/home', 'en')).toBeNull();
        document.body.innerHTML = '';
        addEditFrame(frameDocument('/cms/editframe/default/en/sites/digitall/%E0%A4%A.html'));
        expect(findEditFrameDocument('/sites/digitall/home', 'en')).toBeNull();
    });
});

describe('normalize', () => {
    it('reads curly quotes as straight ones, folds the whitespace and ignores case', () => {
        expect(normalize('  L’équipe\n  dit « Bonjour »  ')).toBe('l\'équipe dit " bonjour "');
        expect(normalize('“Quoted” ‘text’')).toBe('"quoted" \'text\'');
    });

    it('reads nothing as an empty text', () => {
        expect(normalize(null)).toBe('');
        expect(normalize(undefined)).toBe('');
    });
});

describe('locateInFrame', () => {
    it('finds an element of the preview by its id', () => {
        const preview = pageDocument('<p id="intro">Welcome</p>');
        const frame = pageDocument('<div class="jmix"><p id="intro">Welcome, edited</p></div>');
        expect(locateInFrame(preview.getElementById('intro'), frame)).toBe(frame.getElementById('intro'));
    });

    it('does not take an element of jContent\'s own layer for the content, even with the same id', () => {
        const preview = pageDocument('<p id="intro">Welcome</p>');
        const frame = pageDocument('<div id="jahia-portal-root"><p id="intro">Welcome</p></div><section><p id="intro">Welcome</p></section>');
        expect(locateInFrame(preview.getElementById('intro'), frame)).toBe(frame.querySelector('section p'));
    });

    it('finds an element with no id by its tag, its target and its words', () => {
        const preview = pageDocument('<main><a href="/contact">Contact us</a></main>');
        const frame = pageDocument('<div><a href="/other">Contact us</a><a href="/contact">Contact  US</a></div>');
        expect(locateInFrame(preview.querySelector('a'), frame)).toBe(frame.querySelector('a[href="/contact"]'));
    });

    it('takes the repeated content at the same rank', () => {
        const preview = pageDocument('<ul><li>Item</li><li>Item</li><li>Item</li></ul>');
        const frame = pageDocument('<ol><li>Item</li><li>Item</li><li>Item</li></ol>');
        expect(locateInFrame(preview.querySelectorAll('li')[1], frame)).toBe(frame.querySelectorAll('li')[1]);
    });

    it('matches an element with no children itself or not at all, never its container', () => {
        const preview = pageDocument('<figure><img src="/files/chart.png" alt="Chart"></figure>');
        const frame = pageDocument('<figure><img src="/files/other.png" alt="Chart"></figure>');
        expect(locateInFrame(preview.querySelector('img'), frame)).toBeNull();
    });

    it('gives way to the nearest ancestor that matches and holds an element of its tag, when edit mode adds markup inside', () => {
        // The edit frame wraps the paragraph's words in jContent's markup, so the paragraph itself differs
        const preview = pageDocument('<section id="news"><div><p>Read <b>more</b></p></div></section>');
        const frame = pageDocument('<section id="news"><div><p>Read <span class="edit">more</span> <b>here</b></p></div></section>');
        expect(locateInFrame(preview.querySelector('p'), frame)).toBe(frame.getElementById('news'));
    });

    it('climbs no further than four ancestors, nor above the body', () => {
        const preview = pageDocument('<article id="far"><div><div><div><div><p>Text <b>x</b></p></div></div></div></div></article>');
        const frame = pageDocument('<article id="far"><div><div><div><div><p>Changed <b>y</b></p></div></div></div></div></article>');
        expect(locateInFrame(preview.querySelector('p'), frame)).toBeNull();

        const shallow = pageDocument('<p>Text <b>x</b></p>');
        expect(locateInFrame(shallow.querySelector('p'), pageDocument('<p>Other <b>y</b></p>'))).toBeNull();
    });
});

describe('findByText', () => {
    const doc = pageDocument(`
        <div id="jahia-portal-root"><span>Our latest offers for summer</span></div>
        <main>
            <section><h2>Offers</h2><p id="offer">Our <em>latest</em> offers for “summer”, with free delivery on every order today</p></section>
            <script>var text = "Our latest offers";</script>
        </main>`);

    it('finds the tightest element whose words hold the quote, across inline elements', () => {
        expect(findByText(doc, 'our latest offers for "summer"')).toBe(doc.getElementById('offer'));
    });

    it('falls back to the first eight, then four words of an approximate quote', () => {
        expect(findByText(doc, 'Our latest offers for "summer", with free delivery, every day of the week')).toBe(doc.getElementById('offer'));
        expect(findByText(doc, 'with free delivery on something else entirely')).toBe(doc.getElementById('offer'));
    });

    it('never answers a script, nor jContent\'s own layer', () => {
        const chromeOnly = pageDocument('<div id="jahia-portal-root"><b>Edit this</b></div><script>Edit this</script>');
        expect(findByText(chromeOnly, 'Edit this')).toBeNull();
    });

    it('answers null with no document, no body, no quote, a quote under three letters, or no match', () => {
        expect(findByText(null, 'anything')).toBeNull();
        expect(findByText({body: null}, 'anything')).toBeNull();
        expect(findByText(doc, '')).toBeNull();
        expect(findByText(doc, 'ou')).toBeNull();
        expect(findByText(doc, 'nothing like this at all')).toBeNull();
    });
});
