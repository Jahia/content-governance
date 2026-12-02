// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {csvCell, download, downloadCsv, downloadJson} from '../../javascript/common/exportFile.js';

/** What the browser was handed: the file, its name and type, and whether the link left the page again. */
function fakeBrowser() {
    const saved = [];
    vi.stubGlobal('URL', Object.assign(URL, {
        createObjectURL: vi.fn(() => 'blob:jahia/1'),
        revokeObjectURL: vi.fn()
    }));
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function click() {
        saved.push({href: this.href, download: this.download, inPage: document.body.contains(this)});
    });
    return saved;
}

const blobOf = () => URL.createObjectURL.mock.calls[0][0];

describe('csvCell', () => {
    it('quotes every cell and doubles its quotes', () => {
        expect(csvCell('Home')).toBe('"Home"');
        expect(csvCell('the "best" page')).toBe('"the ""best"" page"');
        expect(csvCell('a,b\nc')).toBe('"a,b\nc"');
    });

    it('writes nothing for a missing value, and keeps zero and false', () => {
        expect(csvCell(null)).toBe('""');
        expect(csvCell(undefined)).toBe('""');
        expect(csvCell(0)).toBe('"0"');
        expect(csvCell(false)).toBe('"false"');
    });

    it('neutralises a cell that a spreadsheet would run as a formula', () => {
        ['=SUM(A1)', '+1', '-1', '@cmd', '\tx', '\rx'].forEach(value => {
            expect(csvCell(value)).toBe(`"'${value}"`);
        });
        expect(csvCell('a=b')).toBe('"a=b"');
    });
});

describe('the downloads', () => {
    let saved;
    beforeEach(() => {
        vi.useFakeTimers();
        saved = fakeBrowser();
    });
    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
    });

    it('clicks a link to the file while it is in the page, then takes the link away', () => {
        download('hello', 'text/plain', 'hello.txt');

        expect(saved).toEqual([{href: 'blob:jahia/1', download: 'hello.txt', inPage: true}]);
        expect(document.querySelectorAll('a')).toHaveLength(0);
        expect(blobOf().type).toBe('text/plain');
    });

    it('frees the file only after the click has fired', () => {
        download('hello', 'text/plain', 'hello.txt');

        expect(URL.revokeObjectURL).not.toHaveBeenCalled();
        vi.runAllTimers();
        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:jahia/1');
    });

    it('writes CSV with a BOM, so spreadsheets read accents, and CRLF line ends', async () => {
        downloadCsv(['page', 'count'], [['Accueil été', 2], ['=cmd', null]], 'scan.csv');

        const blob = blobOf();
        expect(blob.type).toBe('text/csv;charset=utf-8');
        // The BOM opens the file; reading it as text would drop it, so its bytes are read
        const bytes = new Uint8Array(await blob.arrayBuffer());
        expect([...bytes.slice(0, 3)]).toEqual([0xEF, 0xBB, 0xBF]);
        expect(new TextDecoder().decode(bytes.slice(3))).toBe('page,count\r\n"Accueil été","2"\r\n"\'=cmd",""\r\n');
        expect(saved[0].download).toBe('scan.csv');
    });

    it('writes indented JSON with no __typename of GraphQL, at any depth', async () => {
        downloadJson({__typename: 'Scan', site: 'digitall', pages: [{__typename: 'Page', path: '/home', tags: ['a']}], none: null}, 'scan.json');

        const blob = blobOf();
        expect(blob.type).toBe('application/json');
        const text = await blob.text();
        expect(text.endsWith('}\n')).toBe(true);
        expect(text).toContain('\n  "site": "digitall"');
        expect(JSON.parse(text)).toEqual({site: 'digitall', pages: [{path: '/home', tags: ['a']}], none: null});
    });
});
