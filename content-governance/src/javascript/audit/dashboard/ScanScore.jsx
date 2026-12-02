import React, {useCallback, useEffect, useState} from 'react';
import PropTypes from 'prop-types';
import {Banner, Button, Chip, Download, TablePagination, Typography} from '@jahia/moonstone';
import {useDateFormat, useGovernanceTranslation} from '../../common/i18n';
import {scanStatus} from '../../geo/api/siteScore';
import {jcontentUrl} from '../../geo/util/jcontentUrl';
import {BarList, FailureMatrix} from '../../geo/charts/Charts';
import {Actions, Card, Hero, HeroTitle, Note, Panel, Ring, scoreTone} from '../../geo/dashboard/Layout';
import tabs from '../../geo/tabs/Tabs.module.css';
import {exportScanCsv, exportScanJson} from './exportScan';

/** The checks that fail on the pages with findings, the ones that fail on the most pages first. */
const failedChecks = (failures, agg, t) => Object.entries(failures.reduce((acc, f) => {
    (f.failed || []).forEach(id => {
        acc[id] = (acc[id] || 0) + 1;
    });
    return acc;
}, {}))
    .sort((x, y) => y[1] - x[1])
    .map(([id, count]) => ({
        id,
        count,
        label: [t(`score.check.${id}.label`), (agg.rules || {})[id]].filter(Boolean).join(' · '),
        severity: (agg.severities || {})[id] || 'advisory'
    }));

/** The score of the site and its movement since the scan before. */
function ScoreHero({agg, previous}) {
    const {t} = useGovernanceTranslation('geo');
    const movement = previous && typeof previous.percent === 'number' ? agg.percent - previous.percent : null;
    return (
        <Hero gauge={<Ring value={agg.percent / 100} text={`${agg.percent} %`} tone={scoreTone(agg.percent)}/>}>
            {/* The ring carries the severity and the headline the words, so that color is never the only signal. */}
            <HeroTitle>{t('score17.headline', {percent: agg.percent})}</HeroTitle>
            {movement !== null && movement !== 0 && (
                <Chip color={movement > 0 ? 'success' : 'danger'}
                      label={t(movement > 0 ? 'score17.up' : 'score17.down', {n: Math.abs(movement)})}/>
            )}
            <Typography variant="caption">
                {t('score17.counts', {scored: agg.scored, critical: agg.criticalPages, unreadable: agg.unreadable})}
            </Typography>
        </Hero>
    );
}

ScoreHero.propTypes = {
    agg: PropTypes.object.isRequired,
    previous: PropTypes.object
};

/** The templates of the site, each with the checks that fail on nearly every page that it renders. */
function Templates({templates}) {
    const {t} = useGovernanceTranslation('geo');
    return (
        <ul className={tabs.checkList}>
            {templates.filter(tpl => tpl.template).map(tpl => {
                const fromTemplate = tpl.fromTemplate || [];
                return (
                    <li key={tpl.template} className={tabs.checkItem}>
                        <span className={tabs.checkText}>
                            <Typography variant="body" className={tabs.checkLabel}>{tpl.template}</Typography>
                            <Typography variant="caption" className={tabs.checkFix}>{t('score17.pages', {count: tpl.pages})}</Typography>
                            {fromTemplate.length > 0 ? (
                                <span className={tabs.agentChips}>
                                    {fromTemplate.map(f => <Chip key={f.check} color="warning" label={t(`score.check.${f.check}.label`)}/>)}
                                </span>
                            ) : (
                                <Typography variant="caption" className={tabs.checkFix}>{t('score17.templateClean')}</Typography>
                            )}
                        </span>
                        <span className={tabs.checkMeta}>
                            <Chip label={t('score17.oneFix', {count: fromTemplate.length})} color={fromTemplate.length > 0 ? 'warning' : 'success'}/>
                        </span>
                    </li>
                );
            })}
        </ul>
    );
}

Templates.propTypes = {
    templates: PropTypes.array.isRequired
};

/** The pages with findings, as a matrix of pages and checks, a page of rows at a time. */
function WorstPages({failures, agg, language}) {
    const {t} = useGovernanceTranslation('geo');
    const [page, setPage] = useState(1);
    const [perPage, setPerPage] = useState(25);
    return (
        <>
            {/* The columns go by how many pages fail them: a check that every page fails is a solid stripe at the left. */}
            <FailureMatrix
                pages={failures.slice((page - 1) * perPage, page * perPage).map(f => ({
                    key: f.path,
                    label: f.title || f.path,
                    sublabel: f.template ? t('score17.template', {name: f.template}) : f.path,
                    href: jcontentUrl(f.path, language) || undefined,
                    failed: f.failed || [],
                    passed: f.passed,
                    total: f.total
                }))}
                checks={failedChecks(failures, agg, t)}
                legend={{
                    critical: t('score.severity.critical'),
                    important: t('score.severity.important'),
                    advisory: t('score.severity.advisory')
                }}
                passLabel={t('score17.pass')}
                tipFor={(pg, c) => `${c.label} · ${pg.label}`}
                columnTipFor={c => t('score17.failsOn', {count: c.count, check: c.label})}
            />
            {failures.length > 10 && (
                <TablePagination currentPage={page}
                                 totalNumberOfRows={failures.length}
                                 rowsPerPage={perPage}
                                 rowsPerPageOptions={[10, 25, 50, 100]}
                                 label={{rowsPerPage: t('score17.rowsPerPage'), of: t('score17.of')}}
                                 onPageChange={setPage}
                                 onRowsPerPageChange={n => {
                                     setPerPage(n);
                                     setPage(1);
                                 }}/>
            )}
        </>
    );
}

WorstPages.propTypes = {
    failures: PropTypes.array.isRequired,
    agg: PropTypes.object.isRequired,
    language: PropTypes.string.isRequired
};

/**
 * What the last site scan found on the published pages of the site in the language of the screen, on Page quality: the
 * score of the site, by section and by template, and the pages with findings. The scan fetches every page once, as an
 * AI crawler; a site administrator runs it or schedules it on Site quality. Example: a template that renders no H1 shows
 * as one fix that covers every page of the template. The server asks the permission publish on the site: a reader
 * without it sees nothing here.
 */
export const ScanScore = ({siteKey, language}) => {
    const {t} = useGovernanceTranslation('geo');
    const {t: tAudit} = useGovernanceTranslation('audit');
    const {formatDateTime} = useDateFormat();
    const [state, setState] = useState({loading: true});

    useEffect(() => {
        let alive = true;
        scanStatus({path: `/sites/${siteKey}`, language})
            .then(scan => alive && setState({scan}))
            .catch(e => alive && setState({hidden: e.code === 403, error: e.code !== 403}));
        return () => {
            alive = false;
        };
    }, [siteKey, language]);

    const download = useCallback(format => (format === 'csv' ? exportScanCsv(siteKey, state.scan, t) : exportScanJson(siteKey, state.scan)),
        [siteKey, state.scan, t]);

    if (state.loading || state.hidden) {
        return null;
    }
    if (state.error) {
        return <Banner variant="danger" title={t('score17.errorTitle')}>{t('score17.error')}</Banner>;
    }

    const run = state.scan.run || {};
    const agg = run.aggregate || null;
    const failures = run.failures || [];
    const exports = agg ? (
        <Actions>
            <Button variant="outlined" icon={<Download/>} label={t('export.csv')} onClick={() => download('csv')}/>
            <Button variant="outlined" icon={<Download/>} label={t('export.json')} onClick={() => download('json')}/>
        </Actions>
    ) : null;

    return (
        <Panel>
            <Card title={tAudit('dashboard.scan.title')} intro={tAudit('dashboard.scan.intro')} aside={exports}>
                {!agg && <Note>{tAudit('dashboard.scan.none')}</Note>}
                {agg && <ScoreHero agg={agg} previous={run.previous || null}/>}
                {agg && <Note>{t('score17.whyFewer', {check: t('score.check.sameContentForCrawlers.label')})}</Note>}
                {agg?.truncated && <Banner variant="warning" title={t('score17.truncatedTitle')}>{t('score17.truncated', {pages: agg.pages})}</Banner>}
                {run.finishedAt && <Typography variant="caption">{t('score17.lastRun', {date: formatDateTime(run.finishedAt)})}</Typography>}
            </Card>
            {agg && (agg.sections || []).length > 0 && (
                <Card title={t('score17.bySection')}>
                    <BarList max={100}
                             format={v => `${v}%`}
                             tipFor={r => t('score17.pages', {count: r.pages})}
                             rows={agg.sections.map(s => ({
                                 key: s.section,
                                 label: s.section,
                                 sublabel: t('score17.pages', {count: s.pages}),
                                 value: s.percent,
                                 pages: s.pages,
                                 status: s.percent >= 80 ? undefined : 'warn'
                             }))}/>
                </Card>
            )}
            {agg && (agg.templates || []).length > 0 && (
                <Card title={t('score17.byTemplate')} intro={t('score17.byTemplateHelp')}>
                    <Templates templates={agg.templates}/>
                </Card>
            )}
            {agg && failures.length > 0 && (
                <Card title={t('score17.worstPages')} intro={t('score17.matrixHelp')}>
                    <WorstPages failures={failures} agg={agg} language={language}/>
                </Card>
            )}
        </Panel>
    );
};

ScanScore.propTypes = {
    siteKey: PropTypes.string.isRequired,
    language: PropTypes.string.isRequired
};
