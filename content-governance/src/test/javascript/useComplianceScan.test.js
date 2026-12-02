// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {act, renderHook, waitFor} from '@testing-library/react';
import {useComplianceScan} from '../../javascript/compliance/useComplianceScan.js';
import {collectRenderedPaths} from '../../javascript/compliance/renderedPaths.js';
import {SCAN_PAGE} from '../../javascript/compliance/scan.gql.js';

// The scan asks the client of the host, which the test gives, in the interface language of jContent's store
const apollo = vi.hoisted(() => ({client: {query: () => {}}}));
vi.mock('@apollo/client', async importOriginal => ({...await importOriginal(), useApolloClient: () => apollo.client}));
vi.mock('react-redux', () => ({useSelector: selector => selector({uilang: 'fr'})}));
vi.mock('../../javascript/compliance/renderedPaths.js', () => ({collectRenderedPaths: vi.fn()}));

const PATH = '/sites/digitall/home';
const REPORT = {findings: [{term: 'cheap'}]};

const answer = report => Promise.resolve({data: {complianceScan: {scanPage: report}}});

/** A query that answers when the test says so. */
function pending() {
    const call = {};
    call.promise = new Promise((resolve, reject) => {
        call.resolve = report => resolve({data: {complianceScan: {scanPage: report}}});
        call.reject = reject;
    });
    return call;
}

const renderScan = (props = {}) => renderHook(p => useComplianceScan(p), {
    initialProps: {path: PATH, language: 'en', active: true, ...props}
});

beforeEach(() => {
    apollo.client = {query: vi.fn(() => answer(REPORT))};
    collectRenderedPaths.mockReturnValue(null);
    vi.spyOn(console, 'error').mockImplementation(() => {});
});

afterEach(() => {
    vi.clearAllMocks();
    vi.restoreAllMocks();
});

describe('useComplianceScan', () => {
    it('does not scan before a domain that reads it shows', () => {
        const {result} = renderScan({active: false});

        expect(result.current.result).toEqual({});
        expect(result.current.uiLanguage).toBe('fr');
        expect(apollo.client.query).not.toHaveBeenCalled();
    });

    it('scans the page in its language, with the texts in the language of the interface', async () => {
        const {result} = renderScan();
        expect(result.current.result).toEqual({loading: true, run: 1});

        await waitFor(() => expect(result.current.result).toEqual({report: REPORT, framed: false, run: 1}));
        expect(apollo.client.query).toHaveBeenCalledWith({
            query: SCAN_PAGE,
            variables: {path: PATH, language: 'en', uiLanguage: 'fr', renderedPaths: []},
            fetchPolicy: 'network-only'
        });
    });

    it('scans what Page Builder shows of the page too, when it shows it', async () => {
        const shown = [PATH, '/sites/digitall/home/footer'];
        collectRenderedPaths.mockReturnValue(shown);
        const {result} = renderScan();

        await waitFor(() => expect(result.current.result).toMatchObject({framed: true}));
        expect(apollo.client.query.mock.calls[0][0].variables.renderedPaths).toEqual(shown);
    });

    it('keeps the error of a scan that failed', async () => {
        const error = new Error('Network error');
        apollo.client.query.mockReturnValue(Promise.reject(error));
        const {result} = renderScan();

        await waitFor(() => expect(result.current.result).toEqual({error, run: 1}));
    });

    it('scans again on demand, and shows only the answer of the last scan', async () => {
        const first = pending();
        const second = pending();
        apollo.client.query.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise);
        const {result} = renderScan();
        act(() => result.current.run());
        expect(result.current.result).toEqual({loading: true, run: 2});

        await act(async () => second.resolve({findings: []}));
        await act(async () => first.resolve(REPORT));

        expect(result.current.result).toEqual({report: {findings: []}, framed: false, run: 2});
    });

    it('ignores the error of a scan that a newer one replaced', async () => {
        const first = pending();
        apollo.client.query.mockReturnValueOnce(first.promise).mockReturnValueOnce(answer(REPORT));
        const {result} = renderScan();
        act(() => result.current.run());
        await waitFor(() => expect(result.current.result).toMatchObject({report: REPORT, run: 2}));
        await act(async () => first.reject(new Error('late')));

        expect(result.current.result).toMatchObject({report: REPORT, run: 2});
    });

    it('ignores the answer of a scan whose domain closed', async () => {
        const first = pending();
        apollo.client.query.mockReturnValueOnce(first.promise);
        const {result, rerender} = renderScan();
        rerender({path: PATH, language: 'en', active: false});
        await act(async () => first.resolve(REPORT));

        expect(result.current.result).toEqual({loading: true, run: 1});
    });

    it('scans again when the page or its language changes', async () => {
        const {result, rerender} = renderScan();
        await waitFor(() => expect(result.current.result.run).toBe(1));
        rerender({path: PATH, language: 'fr', active: true});

        await waitFor(() => expect(result.current.result).toMatchObject({report: REPORT}));
        expect(apollo.client.query).toHaveBeenCalledTimes(2);
        expect(apollo.client.query.mock.calls[1][0].variables.language).toBe('fr');
    });
});
