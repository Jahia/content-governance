import React, {useEffect, useState} from 'react';
import PropTypes from 'prop-types';
import {Banner, Loader, Typography} from '@jahia/moonstone';
import {useDateFormat, useGovernanceTranslation} from '../../common/i18n';
import {scanStatus} from '../api/siteScore';
import {jcontentUrl} from '../util/jcontentUrl';
import {Paged} from '../util/Paged';
import {BarList, FailureMatrix} from '../charts/Charts';
import {Card, Hero, HeroTitle, Panel, PanelHeader, Ring, scoreTone} from '../dashboard/Layout';

/**
 * The content items of the last site scan: the published jmix:mainResource contents with an address of their own,
 * such as news items or articles, scored with the checks of a page and kept apart from the pages. The scan itself
 * runs from the Site score tab. Example: 40 news items at 82 %, then the types, then the items with findings, each
 * list paged for a large site.
 */
export const ContentItemsPanel = ({path, language}) => {
    const {t} = useGovernanceTranslation('geo');
    const {formatDateTime} = useDateFormat();
    const [state, setState] = useState(null);
    const [error, setError] = useState(false);

    useEffect(() => {
        let live = true;
        setState(null);
        setError(false);
        scanStatus({path, language})
            .then(s => live && setState(s))
            .catch(() => live && setError(true));
        return () => {
            live = false;
        };
    }, [path, language]);

    if (error) {
        return <Banner variant="danger" title={t('items.errorTitle')}>{t('score17.error')}</Banner>;
    }
    if (!state) {
        return <Loader size="big"/>;
    }

    const run = state.run || {};
    const items = run.aggregate?.contentItems;
    return (
        <Panel>
            <PanelHeader title={t('items.title')} intro={t('items.intro')}/>
            {run.finishedAt && <Typography variant="caption">{t('score17.lastRun', {date: formatDateTime(run.finishedAt)})}</Typography>}
            <ItemsBody items={items} hasRun={Boolean(run.aggregate)} severities={run.aggregate?.severities || {}} language={language}/>
        </Panel>
    );
};

ContentItemsPanel.propTypes = {
    path: PropTypes.string.isRequired,
    language: PropTypes.string.isRequired
};

/** The score of the content items, their types and the items with findings, or why there is nothing to show. */
function ItemsBody({items, hasRun, severities, language}) {
    const {t} = useGovernanceTranslation('geo');
    if (!hasRun) {
        return <Banner variant="info" title={t('items.noScanTitle')}>{t('items.noScan')}</Banner>;
    }
    if (!items) {
        return <Banner variant="info" title={t('items.olderScanTitle')}>{t('items.olderScan')}</Banner>;
    }
    if (items.items === 0) {
        return <Banner variant="info" title={t('items.noneTitle')}>{t('items.none')}</Banner>;
    }
    return (
        <>
            <Card>
                <Hero gauge={<Ring value={items.percent / 100} text={`${items.percent} %`} tone={scoreTone(items.percent)}/>}>
                    <HeroTitle>{t('items.headline', {percent: items.percent})}</HeroTitle>
                    <Typography variant="caption">
                        {t('items.counts', {scored: items.scored, critical: items.criticalItems})}
                    </Typography>
                </Hero>
                {items.truncated && (
                    <Banner variant="warning" title={t('items.truncatedTitle')}>{t('items.truncated', {items: items.items})}</Banner>
                )}
            </Card>

            {(items.byType || []).length > 0 && (
                <Card title={t('items.byType')}>
                    <Paged rows={items.byType}>
                        {types => (
                            <BarList
                                max={100}
                                format={v => `${v}%`}
                                tipFor={r => t('items.count', {count: r.pages})}
                                rows={types.map(type => ({
                                    key: type.type,
                                    label: type.label || type.type,
                                    sublabel: t('items.count', {count: type.items}),
                                    value: type.percent,
                                    pages: type.items,
                                    status: type.percent >= 80 ? undefined : 'warn'
                                }))}
                            />
                        )}
                    </Paged>
                </Card>
            )}

            {(items.failures || []).length > 0 && (
                <Card title={t('items.withFindings')} intro={t('items.matrixHelp')}>
                    <Paged rows={items.failures}>
                        {rows => <ItemsMatrix rows={rows} all={items.failures} severities={severities} language={language}/>}
                    </Paged>
                </Card>
            )}
        </>
    );
}

ItemsBody.propTypes = {
    items: PropTypes.object,
    hasRun: PropTypes.bool.isRequired,
    // The severity of each check, as the scan recorded it
    severities: PropTypes.object.isRequired,
    language: PropTypes.string.isRequired
};

/** The items of a view against the checks they failed; the columns count every item, so they keep their order. */
function ItemsMatrix({rows, all, severities, language}) {
    const {t} = useGovernanceTranslation('geo');
    const counts = all.reduce((acc, row) => {
        (row.failed || []).forEach(id => {
            acc[id] = (acc[id] || 0) + 1;
        });
        return acc;
    }, {});
    return (
        <FailureMatrix
            pages={rows.map(row => ({
                key: row.path,
                label: row.title || row.path,
                sublabel: row.typeLabel || row.type,
                href: jcontentUrl(row.path, language) || undefined,
                failed: row.failed || [],
                passed: row.passed,
                total: row.total
            }))}
            checks={Object.entries(counts)
                .sort((x, y) => y[1] - x[1])
                .map(([id, count]) => ({id, count, label: t(`score.check.${id}.label`), severity: severities[id] || 'advisory'}))}
            legend={{
                critical: t('score.severity.critical'),
                important: t('score.severity.important'),
                advisory: t('score.severity.advisory')
            }}
            passLabel={t('score17.pass')}
            tipFor={(row, check) => `${check.label} · ${row.label}`}
            columnTipFor={check => t('items.failsOn', {count: check.count, check: check.label})}
        />
    );
}

ItemsMatrix.propTypes = {
    rows: PropTypes.array.isRequired,
    all: PropTypes.array.isRequired,
    severities: PropTypes.object.isRequired,
    language: PropTypes.string.isRequired
};
