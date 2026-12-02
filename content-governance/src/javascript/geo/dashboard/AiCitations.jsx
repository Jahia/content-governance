import React, {useEffect, useMemo, useState} from 'react';
import PropTypes from 'prop-types';
import {useSelector} from 'react-redux';
import {useGovernanceTranslation} from '../../common/i18n';
import {useSiteInfo} from '@jahia/data-helper';
import {EmptyData, Header, LayoutContent, Tab, TabItem} from '@jahia/moonstone';
import {ReportPanel} from '../tabs/ReportPanel';
import {CITATION_VIEWS, SiteCitationsPanel} from '../tabs/SiteCitationsPanel';
import {fetchReportStatus} from '../api/geoReport';
import {tabOfferedAfter} from '../util/reportStatus';
import {languageLabel} from '../util/languageFlag';
import styles from './AiCitations.module.css';

/**
 * The tabs of the screen: the views of the AI citations of BotRank while the site keeps them on, then the written
 * report while a module writes it and answers this user on the site.
 *
 * @param {boolean} citations whether the site keeps the AI citations (`geo.citations`) on
 * @param {boolean} report whether a module writes the report for this user on the site
 * @returns {Array<string>} the ids of the tabs, such as `citations-overview` and `report`
 */
export const aiCitationTabs = (citations, report) => [
    ...(citations ? CITATION_VIEWS.map(view => `citations-${view}`) : []),
    ...(report ? ['report'] : [])
];

/**
 * The AI citations screen, under Additional > SEO: what AI answers do with the site, from BotRank, and the report that a
 * model writes on a click. Rendered by the route only while the site keeps the GEO section on; the citations follow the
 * switch of `geo.citations`. It was the GEO readiness dashboard: the site scan, its schedule and its scores moved to
 * Site quality and Page quality, and the other parts became site rules on Site quality.
 */
export const AiCitations = ({isOn}) => {
    const {t} = useGovernanceTranslation('geo');
    const siteKey = useSelector(state => state.site);
    const language = useSelector(state => state.language);
    const uilang = useSelector(state => state.uilang);
    const [tab, setTab] = useState(null);
    const [reportEnabled, setReportEnabled] = useState(false);

    // Asked per site: a caller without publish on it gets a 403, which reads as "no writer" and offers no tab. Any other
    // failure says nothing about the writer, so the tab stays and says that it could not reach the server.
    useEffect(() => {
        if (!siteKey) {
            return undefined;
        }
        let alive = true;
        fetchReportStatus({path: `/sites/${siteKey}`, language})
            .then(s => alive && setReportEnabled(Boolean(s?.enabled)))
            .catch(e => alive && setReportEnabled(tabOfferedAfter(e)));
        return () => {
            alive = false;
        };
    }, [siteKey, language]);

    const tabs = useMemo(() => aiCitationTabs(isOn('citations'), reportEnabled), [isOn, reportEnabled]);

    const {siteInfo} = useSiteInfo({
        siteKey,
        displayLanguage: language,
        uiLanguage: uilang || language
    });

    if (!siteKey) {
        return null;
    }

    if (!siteInfo?.displayName) {
        // LayoutContent's isLoading replaces the content with its own loader.
        return <LayoutContent hasPadding isLoading/>;
    }

    // The site's own name for this language, so the header reads the way the rest of jContent does.
    const current = (siteInfo.languages || []).find(l => l.language === language);
    const label = languageLabel(language, current && (current.uiLanguageDisplayName || current.displayName));
    const sitePath = `/sites/${siteKey}`;
    // A tab that left the list, such as Report once no writer answers, gives way to the first one.
    const shownTab = tabs.includes(tab) ? tab : tabs[0];

    return (
        <LayoutContent
            hasPadding
            className={styles.layout}
            header={<Header title={t('dashboard.title', {site: siteInfo.displayName, language: label})}/>}
        >
            <div className={styles.content}>
                {tabs.length === 0 && <EmptyData title={t('dashboard.emptyTitle')} message={t('dashboard.empty')}/>}
                {tabs.length > 1 && (
                    <div className={styles.subTabs}>
                        <Tab>
                            {tabs.map(id => (
                                <TabItem key={id}
                                         id={`geo-dash-tab-${id}`}
                                         aria-controls={`geo-dash-panel-${id}`}
                                         label={t(`dashboard.tab.${id}`)}
                                         isSelected={shownTab === id}
                                         onClick={() => setTab(id)}/>
                            ))}
                        </Tab>
                    </div>
                )}
                {shownTab && (
                    // Moonstone's Tab and TabItem speak role tablist and tab: the panel completes the relationship.
                    <div role="tabpanel"
                         id={`geo-dash-panel-${shownTab}`}
                         aria-labelledby={tabs.length > 1 ? `geo-dash-tab-${shownTab}` : undefined}
                         aria-label={tabs.length > 1 ? undefined : t(`dashboard.tab.${shownTab}`)}
                         tabIndex={0}
                    >
                        {shownTab === 'report' ? (
                            <ReportPanel path={sitePath}
                                         language={language}
                                         reportLanguage={uilang || language}
                                         siteKey={siteKey}
                                         siteName={siteInfo.displayName}/>
                        ) : (
                            <SiteCitationsPanel path={sitePath} language={language} view={shownTab.slice('citations-'.length)}/>
                        )}
                    </div>
                )}
            </div>
        </LayoutContent>
    );
};

AiCitations.propTypes = {
    // isOn(tabId): whether the site switched that GEO tab on
    isOn: PropTypes.func.isRequired
};
