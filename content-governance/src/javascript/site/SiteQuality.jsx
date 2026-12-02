import React, {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import PropTypes from 'prop-types';
import {useSelector} from 'react-redux';
import {useApolloClient} from '@apollo/client';
import {useNodeChecks} from '@jahia/data-helper';
import {Banner, Button, Download, EmptyData, Header, LayoutContent, Loader, Reload, Typography} from '@jahia/moonstone';
import {useDateFormat, useGovernanceTranslation} from '../common/i18n';
import {ruleBook} from '../audit/rules';
import {DrawerEntryContext} from '../drawer/DrawerEntryContext';
import {FindingCard} from '../drawer/FindingCard';
import {PassedFold, ResultCard} from '../common/results/ResultCard';
import {levelOf} from '../common/results/levels';
import {RUN_SITE_RULES, SITE_QUALITY, failedCount, siteSections} from './siteRules';
import {exportSiteRulesCsv, exportSiteRulesJson} from './exportSiteRules';
import {SiteScan} from './SiteScan';
import styles from './SiteQuality.module.css';

/** The permission on the site that a run of the site rules needs: the server checks it again. */
const RUN_PERMISSION = 'site-admin';

/** The findings, the rules that passed and the rules that the last run did not check, of one subdomain. */
function SubdomainResults({section}) {
    const {t} = useGovernanceTranslation('site');
    return (
        <section className={styles.subdomain} aria-label={section.label}>
            <Typography component="h3" variant="subheading">{section.label}</Typography>
            {section.help && <Typography className={styles.muted}>{section.help}</Typography>}
            {section.failed.map(finding => (
                <FindingCard key={finding.key} finding={finding} level={levelOf(finding.severity)}/>
            ))}
            {section.unchecked.map(item => (
                <ResultCard key={item.key} level="review" title={item.title} detail={t('notChecked')} rule={item.rule}/>
            ))}
            <PassedFold items={section.passed}/>
        </section>
    );
}

SubdomainResults.propTypes = {
    section: PropTypes.shape({
        id: PropTypes.string.isRequired,
        label: PropTypes.string.isRequired,
        help: PropTypes.string,
        failed: PropTypes.array.isRequired,
        passed: PropTypes.array.isRequired,
        unchecked: PropTypes.array.isRequired
    }).isRequired
};

/** The state of the last run: when it ran and how many site rules failed, or that the site rules never ran. */
function RunSummary({run, failed}) {
    const {t} = useGovernanceTranslation('site');
    const {formatDateTime} = useDateFormat();
    if (!run) {
        return <Typography component="h2" variant="heading">{t('neverRun')}</Typography>;
    }
    return (
        <>
            <Typography component="h2" variant="heading">{failed > 0 ? t('summary', {count: failed}) : t('summaryNone')}</Typography>
            <Typography className={styles.muted}>{t('lastRun', {date: formatDateTime(run.ranAt)})}</Typography>
        </>
    );
}

RunSummary.propTypes = {
    run: PropTypes.shape({ranAt: PropTypes.string.isRequired}),
    failed: PropTypes.number.isRequired
};

/** Reads what the screen shows, and runs the site rules. */
function useSiteQuality(siteKey, uiLanguage) {
    const client = useApolloClient();
    const [state, setState] = useState({loading: true});
    const [running, setRunning] = useState(false);
    const [runError, setRunError] = useState(null);
    const readId = useRef(0);

    const load = useCallback(() => {
        const id = ++readId.current;
        setState({loading: true});
        client.query({query: SITE_QUALITY, variables: {siteKey, language: uiLanguage}, fetchPolicy: 'no-cache'})
            .then(({data}) => id === readId.current && setState({data: data.contentGovernance}))
            .catch(error => {
                if (id === readId.current) {
                    console.error('[content-governance] the site rules could not be read', error);
                    setState({error});
                }
            });
    }, [client, siteKey, uiLanguage]);

    useEffect(() => {
        load();
        return () => {
            readId.current++;
        };
    }, [load]);

    const run = useCallback(() => {
        setRunning(true);
        setRunError(null);
        client.mutate({mutation: RUN_SITE_RULES, variables: {siteKey}, fetchPolicy: 'no-cache'})
            .then(({data}) => {
                const ran = data.contentGovernance.runSiteRules;
                setState(current => (current.data ? {data: {...current.data, siteRuleRun: ran}} : current));
            })
            .catch(error => {
                console.error('[content-governance] the site rules could not run', error);
                setRunError(error);
            })
            .finally(() => setRunning(false));
    }, [client, siteKey]);

    return {state, load, run, running, runError};
}

/**
 * The Site quality screen, in jContent's Additional accordion beside Page quality: what the site rules found on the
 * site, by domain and subdomain as the drawer shows the findings of a page, and the site scan. A site rule judges the
 * whole site, such as `geo.llmsPresent`, or reads what the site scan found on every page, such as `geo.pagesLinked`.
 * The site scan runs them, and a site administrator runs them here. A finding offers what "Fixed by" picks: an
 * administrator finding opens the screen that fixes it, such as Additional › SEO › Llms.txt.
 */
export const SiteQuality = ({siteKey, language, uiLanguage}) => {
    const {t} = useGovernanceTranslation('site');
    const {state, load, run, running, runError} = useSiteQuality(siteKey, uiLanguage);
    const {checksResult: canRun} = useNodeChecks({path: `/sites/${siteKey}`}, {requiredPermission: [RUN_PERMISSION]});
    const {data} = state;
    const book = useMemo(() => (data ? ruleBook(data.contentRules, uiLanguage) : null), [data, uiLanguage]);
    const sections = useMemo(() => (book ? siteSections(data.contentDomains, book, data.siteRuleRun) : []), [book, data]);
    const context = useMemo(() => ({
        path: `/sites/${siteKey}`,
        language,
        findings: [],
        actions: [],
        panels: [],
        fixers: [],
        ruleOf: id => book?.find(id),
        previewDocument: () => null,
        onEdit: null
    }), [siteKey, language, book]);

    const header = (
        <Header
            title={t('title')}
            mainActions={[
                <Button key="csv" variant="outlined" size="big" icon={<Download/>} label={t('exportCsv')}
                        isDisabled={!data?.siteRuleRun} onClick={() => exportSiteRulesCsv(siteKey, data.siteRuleRun, sections)}/>,
                <Button key="json" variant="outlined" size="big" icon={<Download/>} label={t('exportJson')}
                        isDisabled={!data?.siteRuleRun} onClick={() => exportSiteRulesJson(siteKey, data.siteRuleRun)}/>,
                <Button key="refresh" variant="outlined" size="big" icon={<Reload/>} label={t('refresh')}
                        isDisabled={Boolean(state.loading)} onClick={load}/>,
                ...(canRun ? [
                    <Button key="run" color="accent" size="big" label={running ? t('running') : t('run')}
                            isDisabled={running || !data} onClick={run}/>
                ] : [])
            ]}
        />
    );

    const content = (
        <div className={styles.content} aria-live="polite" aria-busy={Boolean(state.loading || running)}>
            {state.loading && (
                <div className={`${styles.card} ${styles.loading}`}>
                    <Loader size="big"/>
                </div>
            )}
            {state.error && (
                <Banner variant="danger" title={t('errorTitle')}>
                    <Typography>{t('error')}</Typography>
                </Banner>
            )}
            {runError && (
                <Banner variant="danger" title={t('runErrorTitle')}>
                    <Typography>{t('error')}</Typography>
                </Banner>
            )}
            {data && (
                <section className={styles.card}>
                    <RunSummary run={data.siteRuleRun} failed={failedCount(sections)}/>
                    <Typography className={styles.muted}>{t('hint')}</Typography>
                    {sections.length === 0 && <EmptyData title={t('emptyTitle')} message={t('empty')}/>}
                    <DrawerEntryContext.Provider value={context}>
                        {sections.map(domain => (
                            <section key={domain.id} className={styles.domain} aria-label={domain.label}>
                                <Typography component="h2" variant="heading">{domain.label}</Typography>
                                {domain.subdomains.map(section => <SubdomainResults key={section.id} section={section}/>)}
                            </section>
                        ))}
                    </DrawerEntryContext.Provider>
                </section>
            )}
            <SiteScan siteKey={siteKey} language={language} onScanned={load}/>
        </div>
    );

    return (
        <div className={styles.root}>
            <LayoutContent hasPadding header={header} content={content}/>
        </div>
    );
};

SiteQuality.propTypes = {
    siteKey: PropTypes.string.isRequired,
    // The language of the content, which an Open of a finding keeps
    language: PropTypes.string.isRequired,
    // The editor's interface language, for the texts of the rules
    uiLanguage: PropTypes.string.isRequired
};

/** jContent app route: remounts on a site switch, so the screen always matches the selector. */
export const SiteQualityRoute = () => {
    const siteKey = useSelector(state => state.site);
    const language = useSelector(state => state.language);
    const uiLanguage = useSelector(state => state.uilang) || 'en';
    return <SiteQuality key={siteKey} siteKey={siteKey} language={language} uiLanguage={uiLanguage}/>;
};
