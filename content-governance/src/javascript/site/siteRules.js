import {gql} from '@apollo/client';
import {itemOf, severityOf} from '../audit/ruleViews';
import {governanceDomains} from '../drawer/layout';

/**
 * What the Site quality screen reads: the domains of the site, its rules with their texts, and the last run of its site
 * rules. A site rule is a rule whose check judges the whole site (`siteRule`), such as `geo.llmsPresent`: it runs once
 * per site, in the site scan of GEO readiness or from this screen, and the drawer of a page never shows it.
 */

const RUN_FIELDS = `
    ranAt
    results {
        ruleId
        passed
        values
        findings {
            ruleId
            severity
            text
            context
            locator
            values
            contentId
            property
        }
    }
`;

export const SITE_QUALITY = gql`
    query ContentGovernanceSiteQuality($siteKey: String!, $language: String) {
        contentGovernance {
            contentDomains(siteKey: $siteKey, language: $language) {
                id
                label
                panel
                subdomains {
                    id
                    label
                    help
                }
            }
            contentRules(siteKey: $siteKey, language: $language) {
                id
                subdomain
                checkType
                evaluator
                runtime
                title {
                    form
                    text
                }
                label
                advice
                severity
                enabled
                fixer
                unit
                minimum
                maximum
                trigger
                siteRule
            }
            siteRuleRun(siteKey: $siteKey) {
                ${RUN_FIELDS}
            }
        }
    }
`;

export const RUN_SITE_RULES = gql`
    mutation ContentGovernanceRunSiteRules($siteKey: String!) {
        contentGovernance {
            runSiteRules(siteKey: $siteKey) {
                ${RUN_FIELDS}
            }
        }
    }
`;

/** The values of a result or a finding as the GraphQL API sends them, a JSON text, as an object. */
const parsed = values => {
    if (typeof values !== 'string') {
        return values || {};
    }
    try {
        return JSON.parse(values);
    } catch {
        return {};
    }
};

/**
 * The site rules of a site, by domain and subdomain in the order of the layout of the site, each with what its last
 * run found. A site rule that the site switches off, or whose subdomain the site does not show, is left out.
 *
 * Example: `geo.llmsPresent` failed with the status 404 gives, under SEO & GEO › Site files, one card "The site serves no
 * llms.txt" with the occurrence 404 at the address of the file.
 *
 * @param {Array<object>} domains what `contentDomains` gives
 * @param {{all: function(): Array<object>, word: function(string, object): object}} book the rules (`ruleBook`)
 * @param {?{results: Array<{ruleId: string, passed: boolean, values: (string|object), findings: Array<object>}>}} run
 *     the last run, or null when the site rules never ran
 * @returns {Array<{id: string, label: string, subdomains: Array<{id: string, label: string, help: ?string,
 *     failed: Array<object>, passed: Array<object>, unchecked: Array<object>}>}>} the domains that hold a site rule;
 *     `failed` are the findings as the cards of the drawer read them (`{key, rule, severity, title, detail, items}`),
 *     `passed` and `unchecked` the rules that passed and that the last run did not check
 */
export function siteSections(domains, book, run) {
    const results = new Map((run?.results || []).map(result => [result.ruleId, result]));
    const siteRules = book.all().filter(rule => rule.siteRule && rule.enabled !== false && rule.subdomain);
    return governanceDomains(domains).map(domain => ({
        id: domain.id,
        label: domain.label,
        subdomains: domain.subdomains
            .map(subdomain => sectionOf(subdomain, siteRules.filter(rule => rule.subdomain === subdomain.id), results, book))
            .filter(section => section.failed.length + section.passed.length + section.unchecked.length > 0)
    })).filter(domain => domain.subdomains.length > 0);
}

/** The card of a site rule that failed, as the cards of the drawer read it. */
function failedCard(rule, findings, text) {
    return {
        key: rule.id,
        rule: rule.id,
        severity: severityOf(findings, rule.severity || 'minor'),
        title: text.title,
        detail: text.detail,
        items: findings.map(finding => itemOf({...finding, values: parsed(finding.values)}))
    };
}

/** The site rules of one subdomain, sorted into the rules that failed, that passed and that the last run did not check. */
function sectionOf(subdomain, rules, results, book) {
    const section = {id: subdomain.id, label: subdomain.label, help: subdomain.help || null, failed: [], passed: [], unchecked: []};
    rules.forEach(rule => {
        const result = results.get(rule.id);
        if (!result) {
            section.unchecked.push({key: rule.id, rule: rule.id, title: book.word(rule.id, {}).label});
            return;
        }
        const findings = result.findings || [];
        // A site rule of the scan counts its findings in its values, beyond the first ones that the run keeps
        const text = book.word(rule.id, {count: findings.length, ...(findings[0] ? {value: findings[0].text} : {}), ...parsed(result.values)});
        if (result.passed) {
            section.passed.push({key: rule.id, rule: rule.id, title: text.label});
        } else {
            section.failed.push(failedCard(rule, findings, text));
        }
    });
    return section;
}

/**
 * @param {Array<{subdomains: Array<{failed: Array<object>}>}>} sections what `siteSections` gives
 * @returns {number} the site rules that failed
 */
export const failedCount = sections => sections.reduce((sum, domain) => sum + domain.subdomains
    .reduce((count, subdomain) => count + subdomain.failed.length, 0), 0);
