import {downloadCsv, downloadJson} from '../../common/exportFile';

const CSV_COLUMNS = ['finding', 'findingLabel', 'severity', 'title', 'jcrPath', 'template'];

const baseName = (siteKey, scan) => `site-scan-${siteKey}-${scan.language}-${producedAt(scan).slice(0, 10)}`;

/** When the scan finished, else when it started, else now: the export always has a date. */
const producedAt = scan => scan.run?.finishedAt || scan.run?.startedAt || new Date().toISOString();

/**
 * One row per check that failed on a page of the last site scan, as Page quality shows them. A failed check is named
 * by the id of its rule; a scan stored before the catalog names the check. The codes in `finding` stay the same in
 * every language; `findingLabel` is in the language of the interface.
 *
 * @param {object} scan the stored scan, as the action scanStatus of the servlet site-scan gives it
 * @param {function(string, object): string} t the translation function of `geo`
 * @returns {Array<Array<string>>} the rows, in the order of CSV_COLUMNS
 */
export const scanRows = (scan, t) => {
    const severities = scan.run?.aggregate?.severities || {};
    const rules = scan.run?.aggregate?.rules || {};
    return (scan.run?.failures || []).flatMap(page => (page.failed || []).map(check => [
        rules[check] || check, t(`score.check.${check}.label`), severities[check], page.title, page.path, page.template
    ]));
};

export const exportScanCsv = (siteKey, scan, t) => downloadCsv(CSV_COLUMNS, scanRows(scan, t), `${baseName(siteKey, scan)}.csv`);

/** The scores of the last site scan, with the site and the time it was produced. The site rules export their own run. */
export const exportScanJson = (siteKey, scan) => downloadJson({
    siteKey,
    language: scan.language,
    producedAt: producedAt(scan),
    run: scan.run
}, `${baseName(siteKey, scan)}.json`);
