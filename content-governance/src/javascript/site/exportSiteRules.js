import {downloadCsv, downloadJson} from '../common/exportFile';

const CSV_COLUMNS = ['domain', 'subdomain', 'rule', 'severity', 'title', 'finding', 'problem', 'context'];

const baseName = (siteKey, run) => `site-quality-${siteKey}-${(run?.ranAt || new Date().toISOString()).slice(0, 10)}`;

/**
 * One row per finding of a site rule that failed, in the order of the screen. A card with no finding gives one row.
 * Example: `geo.pagesLinked` with two pages gives two rows, each with the title of a page and its address.
 *
 * @param {Array<object>} sections what `siteSections` gives
 * @returns {Array<Array<string>>} the rows, in the order of CSV_COLUMNS
 */
export const siteRuleRows = sections => sections.flatMap(domain => domain.subdomains.flatMap(subdomain =>
    subdomain.failed.flatMap(card => cardRows(domain.label, subdomain.label, card))));

/** The rows of one failed card: one per finding, or one with no finding. */
function cardRows(domain, subdomain, card) {
    const row = item => [domain, subdomain, card.rule, card.severity, card.title,
        item?.text || '', item?.values?.problem || '', item?.context || ''];
    return card.items.length > 0 ? card.items.map(row) : [row(null)];
}

export const exportSiteRulesCsv = (siteKey, run, sections) =>
    downloadCsv(CSV_COLUMNS, siteRuleRows(sections), `${baseName(siteKey, run)}.csv`);

/** The last run of the site rules as the server gives it, with the site. */
export const exportSiteRulesJson = (siteKey, run) => downloadJson({siteKey, ...run}, `${baseName(siteKey, run)}.json`);
