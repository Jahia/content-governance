import {describe, expect, it} from 'vitest';
import {ruleBook} from '../../javascript/audit/rules.js';
import {failedCount, siteSections} from '../../javascript/site/siteRules.js';
import {siteRuleRows} from '../../javascript/site/exportSiteRules.js';

/** The domains of a site as `contentDomains` gives them, with the domain of another panel. */
const DOMAINS = [
    {id: 'quality', label: 'Page quality', panel: 'governance', subdomains: [{id: 'links', label: 'Links'}]},
    {id: 'geo', label: 'SEO & GEO', panel: 'governance', subdomains: [
        {id: 'geo.files', label: 'Site files', help: 'robots.txt and llms.txt'}, {id: 'geo.crawlers', label: 'Crawler access'}]},
    {id: 'acme.chat', label: 'Chat', panel: 'chat', subdomains: [{id: 'acme.answers', label: 'Answers'}]}
];

/** The rules of the site: three site rules on, one site rule off, and a rule of a page. */
const BOOK = ruleBook([
    {id: 'geo.robotsPresent', subdomain: 'geo.files', siteRule: true, severity: 'moderate', fixer: 'administrator',
        label: 'robots.txt is served', title: [{form: 'other', text: 'The site serves no robots.txt'}]},
    {id: 'geo.llmsPresent', subdomain: 'geo.files', siteRule: true, severity: 'minor', fixer: 'administrator',
        label: 'llms.txt is served', title: [{form: 'other', text: 'The site serves no llms.txt'}],
        advice: 'Serve an llms.txt file.'},
    {id: 'geo.namedInRobots', subdomain: 'geo.crawlers', siteRule: true, severity: 'minor',
        label: 'AI crawlers named in robots.txt'},
    {id: 'geo.pagesLinked', subdomain: 'geo.crawlers', siteRule: true, severity: 'moderate', label: 'Every published page is linked',
        title: [{form: 'one', text: 'No page links to {{count}} published page'}, {form: 'other', text: 'No page links to {{count}} published pages'}]},
    {id: 'acme.siteOff', subdomain: 'geo.files', siteRule: true, enabled: false, label: 'Off'},
    {id: 'links.broken', subdomain: 'links', siteRule: false, label: 'Broken links'}
]);

/** A run whose robots.txt check passed and whose llms.txt check failed with the status 404. */
const RUN = {
    ranAt: '2026-12-02T09:30:00Z',
    results: [
        {ruleId: 'geo.robotsPresent', passed: true, values: '{}', findings: []},
        {ruleId: 'geo.llmsPresent', passed: false, values: '{}', findings: [
            {ruleId: 'geo.llmsPresent', severity: 'minor', text: '404', context: 'https://www.acme.com/llms.txt', values: '{}'}]}
    ]
};

describe('siteSections', () => {
    it('places each site rule on in its subdomain, in the order of the layout, and leaves the rules of a page out', () => {
        const sections = siteSections(DOMAINS, BOOK, RUN);

        expect(sections.map(domain => domain.id)).toEqual(['geo']);
        expect(sections[0].subdomains.map(subdomain => subdomain.id)).toEqual(['geo.files', 'geo.crawlers']);
    });

    it('gives a failed rule the card of the drawer, with its occurrences, and folds a passed rule', () => {
        const [files] = siteSections(DOMAINS, BOOK, RUN)[0].subdomains;

        expect(files.failed).toEqual([{
            key: 'geo.llmsPresent',
            rule: 'geo.llmsPresent',
            severity: 'minor',
            title: 'The site serves no llms.txt',
            detail: 'Serve an llms.txt file.',
            items: [{text: '404', context: 'https://www.acme.com/llms.txt'}]
        }]);
        expect(files.passed).toEqual([{key: 'geo.robotsPresent', rule: 'geo.robotsPresent', title: 'robots.txt is served'}]);
        expect(files.help).toBe('robots.txt and llms.txt');
    });

    it('names a site rule that the last run did not check, such as a rule switched on after it', () => {
        const crawlers = siteSections(DOMAINS, BOOK, RUN)[0].subdomains[1];

        expect(crawlers.unchecked).toEqual([
            {key: 'geo.namedInRobots', rule: 'geo.namedInRobots', title: 'AI crawlers named in robots.txt'},
            {key: 'geo.pagesLinked', rule: 'geo.pagesLinked', title: 'Every published page is linked'}
        ]);
    });

    it('lists every site rule as not checked while the site rules never ran', () => {
        const sections = siteSections(DOMAINS, BOOK, null);

        expect(sections[0].subdomains.flatMap(subdomain => subdomain.unchecked.map(item => item.rule)))
            .toEqual(['geo.robotsPresent', 'geo.llmsPresent', 'geo.namedInRobots', 'geo.pagesLinked']);
        expect(failedCount(sections)).toBe(0);
    });

    it('titles a site rule of the scan with the count of its values, beyond the findings that the run keeps', () => {
        const run = {results: [{ruleId: 'geo.pagesLinked', passed: false, values: '{"count":120}', findings: [
            {ruleId: 'geo.pagesLinked', severity: 'moderate', text: 'Lost', context: '/en/lost.html', values: '{"problem":"notLinked","title":"Lost"}'}]}]};

        const [card] = siteSections(DOMAINS, BOOK, run)[0].subdomains.find(subdomain => subdomain.id === 'geo.crawlers').failed;

        expect(card.title).toBe('No page links to 120 published pages');
        expect(card.items).toEqual([{text: 'Lost', context: '/en/lost.html', values: {problem: 'notLinked', title: 'Lost'}}]);
    });

    it('exports one row per finding of a failed site rule, in the order of the screen', () => {
        expect(siteRuleRows(siteSections(DOMAINS, BOOK, RUN))).toEqual([
            ['SEO & GEO', 'Site files', 'geo.llmsPresent', 'minor', 'The site serves no llms.txt', '404', '', 'https://www.acme.com/llms.txt']
        ]);
    });

    it('counts the site rules that failed', () => {
        expect(failedCount(siteSections(DOMAINS, BOOK, RUN))).toBe(1);
        expect(siteSections([], BOOK, RUN)).toEqual([]);
    });
});
