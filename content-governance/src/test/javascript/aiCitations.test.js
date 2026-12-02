import {describe, expect, it, vi} from 'vitest';

// The screen imports Moonstone, jContent's data helper and the panels: the test reads its list of tabs only
vi.mock('@jahia/moonstone', () => ({}));
vi.mock('@jahia/data-helper', () => ({}));
vi.mock('react-redux', () => ({}));
vi.mock('../../javascript/geo/tabs/ReportPanel', () => ({}));
vi.mock('../../javascript/geo/tabs/SiteCitationsPanel', () => ({CITATION_VIEWS: ['overview', 'ranking', 'pages', 'engines']}));

const {aiCitationTabs} = await import('../../javascript/geo/dashboard/AiCitations.jsx');

describe('aiCitationTabs', () => {
    it('lists the views of the AI citations, then the report', () => {
        expect(aiCitationTabs(true, true)).toEqual(['citations-overview', 'citations-ranking', 'citations-pages', 'citations-engines', 'report']);
    });

    it('keeps the report alone while the site switches the AI citations off', () => {
        expect(aiCitationTabs(false, true)).toEqual(['report']);
    });

    it('lists nothing while the site switches the AI citations off and no module writes the report', () => {
        expect(aiCitationTabs(false, false)).toEqual([]);
    });
});
