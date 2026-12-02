import {describe, expect, it} from 'vitest';
import {collapse, diffLines, hasChanges} from '../../javascript/geo/util/diffLines.js';

const ctx = text => ({type: 'ctx', text});
const del = text => ({type: 'del', text});
const add = text => ({type: 'add', text});

describe('diffLines', () => {
    it('keeps every line of two equal files as context', () => {
        expect(diffLines('User-agent: *\nDisallow:', 'User-agent: *\nDisallow:'))
            .toEqual([ctx('User-agent: *'), ctx('Disallow:')]);
    });

    it('shows a changed line as removed before added, between the lines that stay', () => {
        const before = 'User-agent: GPTBot\nDisallow: /\n\nUser-agent: *';
        const after = 'User-agent: GPTBot\nAllow: /\n\nUser-agent: *';
        expect(diffLines(before, after)).toEqual([
            ctx('User-agent: GPTBot'), del('Disallow: /'), add('Allow: /'), ctx(''), ctx('User-agent: *')
        ]);
    });

    it('shows lines added at the end, and lines removed at the end', () => {
        expect(diffLines('a', 'a\nb\nc')).toEqual([ctx('a'), add('b'), add('c')]);
        expect(diffLines('a\nb\nc', 'a')).toEqual([ctx('a'), del('b'), del('c')]);
    });

    it('keeps the longest run of common lines, so a block moved down reads as one insertion', () => {
        expect(diffLines('b\nc\nd', 'a\nb\nc\nd')).toEqual([add('a'), ctx('b'), ctx('c'), ctx('d')]);
    });

    it('reads a missing file as one empty line, as a robots.txt that does not exist yet', () => {
        expect(diffLines(null, 'User-agent: *')).toEqual([del(''), add('User-agent: *')]);
        expect(diffLines(undefined, undefined)).toEqual([ctx('')]);
    });

    it('replaces everything above 800 lines, so a huge file cannot lock the browser of the editor', () => {
        const big = Array.from({length: 801}, (_, i) => `line ${i}`).join('\n');
        const rows = diffLines(big, big);
        expect(rows).toHaveLength(1602);
        expect(rows.slice(0, 801).every(row => row.type === 'del')).toBe(true);
        expect(rows.slice(801).every(row => row.type === 'add')).toBe(true);
    });

    it('still compares a file of exactly 800 lines line by line', () => {
        const lines = Array.from({length: 800}, (_, i) => `line ${i}`).join('\n');
        expect(diffLines(lines, lines).every(row => row.type === 'ctx')).toBe(true);
    });
});

describe('collapse', () => {
    const rows = [ctx('1'), ctx('2'), ctx('3'), ctx('4'), del('5'), ctx('6'), ctx('7'), ctx('8'), ctx('9'), ctx('10')];

    it('keeps two unchanged lines either side of an edit, and counts the lines it drops', () => {
        expect(collapse(rows)).toEqual([
            {type: 'gap', count: 2}, ctx('3'), ctx('4'), del('5'), ctx('6'), ctx('7'), {type: 'gap', count: 3}
        ]);
    });

    it('takes another width of context', () => {
        expect(collapse(rows, 0)).toEqual([{type: 'gap', count: 4}, del('5'), {type: 'gap', count: 5}]);
    });

    it('joins the context of two close edits without a gap between them', () => {
        const close = [del('a'), ctx('b'), ctx('c'), ctx('d'), add('e')];
        expect(collapse(close)).toEqual(close);
    });

    it('collapses a diff with no edit into one gap', () => {
        expect(collapse([ctx('a'), ctx('b')])).toEqual([{type: 'gap', count: 2}]);
        expect(collapse([])).toEqual([]);
    });
});

describe('hasChanges', () => {
    it('is true only when a line is added or removed', () => {
        expect(hasChanges([ctx('a'), {type: 'gap', count: 3}])).toBe(false);
        expect(hasChanges([ctx('a'), add('b')])).toBe(true);
        expect(hasChanges([del('a')])).toBe(true);
    });
});
