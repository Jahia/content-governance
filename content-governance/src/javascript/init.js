import React, {Suspense, lazy} from 'react';
import PropTypes from 'prop-types';
import {useSelector} from 'react-redux';
import i18next from 'i18next';
import {registry} from '@jahia/ui-extender';
import {Header, LayoutContent, Loader} from '@jahia/moonstone';
import {GovernanceAction} from './drawer/GovernanceAction';
import {registerOwnPanel} from './drawer/ownTabs';
import {registerDrawerApi, registerResultPatterns} from './drawer/drawerApi';
import {registerChecks} from './checks/register';
import {PublishCheckAction} from './publish/PublishCheckAction';
import {SectionGate} from './common/SectionGate';
import {NS} from './common/i18n';
import {MODULE} from './common/module';

// What jContent loads when it starts is the header button and the route entries: the drawer, the
// dashboards and the settings panel load the first time they are opened, and only the editor's
// language is loaded. Every language file holds every key (they are kept in sync).
const LOCALES = {
    en: () => import('../main/resources/javascript/locales/en.json'),
    fr: () => import('../main/resources/javascript/locales/fr.json'),
    de: () => import('../main/resources/javascript/locales/de.json'),
    es: () => import('../main/resources/javascript/locales/es.json')
};

// The key of the group of the module in jContent's Additional accordion, which its entries target
const GROUP = 'contentGovernanceGroup';

const named = (load, name) => lazy(() => load().then(module => ({default: module[name]})));
const GeoDashboard = named(() => import('./geo/dashboard/GeoDashboard'), 'GeoDashboard');
const ComplianceDashboardRoute = named(() => import('./compliance/dashboard/ComplianceDashboard'), 'ComplianceDashboardRoute');
const SettingsPanel = named(() => import('./settings/SettingsPanel'), 'SettingsPanel');
const RulesScreen = named(() => import('./layout/RulesScreen'), 'RulesScreen');
const DefaultRulesScreen = named(() => import('./layout/RulesScreen'), 'DefaultRulesScreen');
const AuditDashboardRoute = named(() => import('./audit/dashboard/AuditDashboard'), 'AuditDashboardRoute');
const SiteQualityScreen = named(() => import('./site/SiteQuality'), 'SiteQualityRoute');

/** The language of the editor's interface that the module ships, else English (i18next's fallback). */
function uiLanguage() {
    const lang = (i18next.language || globalThis.contextJsParameters?.uilang || 'en').slice(0, 2).toLowerCase();
    return LOCALES[lang] ? lang : 'en';
}

// Loaded before anything is registered, so the labels exist when jContent first draws them.
async function registerTranslations() {
    const lang = uiLanguage();
    if (!i18next.hasResourceBundle(lang, NS)) {
        const module = await LOCALES[lang]();
        const resource = module.default || module;
        i18next.addResourceBundle(lang, NS, resource[NS], true, true);
    }
}

/** A screen that loads on first use, with Jahia's empty layout and a loader meanwhile. */
const Loading = ({title, children}) => (
    <Suspense fallback={<LayoutContent hasPadding header={<Header title={title}/>} content={<Loader size="big"/>}/>}>
        {children}
    </Suspense>
);

Loading.propTypes = {
    title: PropTypes.string.isRequired,
    children: PropTypes.node.isRequired
};

const GeoDashboardRoute = () => {
    const title = i18next.t(`${NS}:geo.dashboard.navLabel`);
    return (
        <SectionGate section="geo" title={title}>
            {isOn => <Loading title={title}><GeoDashboard isOn={isOn}/></Loading>}
        </SectionGate>
    );
};

const ComplianceRoute = () => {
    const title = i18next.t(`${NS}:compliance.dashboard.navLabel`);
    return (
        <SectionGate section="compliance" title={title}>
            {() => <Loading title={title}><ComplianceDashboardRoute/></Loading>}
        </SectionGate>
    );
};

const PageQualityRoute = () => {
    const title = i18next.t(`${NS}:audit.dashboard.navLabel`);
    return (
        <SectionGate section="quality" title={title}>
            {() => <Loading title={title}><AuditDashboardRoute/></Loading>}
        </SectionGate>
    );
};

const SiteQualityRoute = () => (
    <Loading title={i18next.t(`${NS}:site.title`)}><SiteQualityScreen/></Loading>
);

const SettingsRoute = () => (
    <Loading title={i18next.t(`${NS}:settings.navLabel`)}><SettingsPanel/></Loading>
);

const RulesRoute = () => {
    const siteKey = useSelector(state => state.site);
    return <Loading title={i18next.t(`${NS}:rulesScreen.title`)}><RulesScreen siteKey={siteKey}/></Loading>;
};

const DefaultRulesRoute = () => (
    <Loading title={i18next.t(`${NS}:rulesScreen.defaultsTitle`)}><DefaultRulesScreen/></Loading>
);

function register() {
    // A shield with a check mark: governance of what is published.
    const buttonIcon = globalThis.jahia?.moonstone?.toIconComponent(
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="24" height="24" fill="currentColor">' +
        '<path d="M12 1 3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm-2 16-4-4 1.41-1.41L10 14.17l6.59-6.59L18 9l-8 8z"/>' +
        '</svg>'
    );

    // The panels of the drawer: governance before those of other modules, such as the chat of AI
    // Assistant. The governance panel shows the domains of the layout of the site, then the tabs of
    // other modules.
    registerOwnPanel(buttonIcon);
    // openPanel(id, context) for other modules, such as an action on a finding that opens the chat
    registerDrawerApi();
    // The result patterns of the drawer, for the tabs of other modules
    registerResultPatterns();

    // The checks that Page quality runs in the browser: axe-core, the web vitals and eco-design
    registerChecks();

    // One button per panel of the drawer, on a site that enables the module and keeps the panel
    // switched on. The governance panel shows on a page or a main resource that it can check, while
    // the layout of the site keeps one of its domains on, or the site one of its tabs.
    registry.add('action', 'contentGovernance', {
        targets: ['headerPrimaryActions:890'],
        buttonIcon,
        buttonLabel: `${NS}:drawer.action`,
        component: GovernanceAction
    });

    // At the top of jContent's Publish menu, for the page in view: what the latest audit and the
    // compliance scan found, opening the drawer. jContent's own publish actions are untouched.
    registry.add('action', 'contentGovernancePublishCheck', {
        targets: ['publishMenu:-1'],
        buttonIcon,
        component: PublishCheckAction
    });

    // Site dashboards stay where editors know them, in jContent's Additional accordion: GEO
    // readiness next to Robots.txt and Sitemap (robots.txt and llms.txt belong to the site), the
    // compliance report beside the other site reports.
    registry.add('adminRoute', 'siteSettingsSeo/geoReadiness', {
        targets: ['jcontent-siteSettingsSeo:80'],
        label: `${NS}:geo.dashboard.navLabel`,
        isSelectable: true,
        requiredPermission: 'publish',
        requireModuleInstalledOnSite: MODULE,
        render: () => <GeoDashboardRoute/>
    });
    // The group of the reports and of the rules of the module in jContent's Additional accordion: it opens to
    // Page quality, Site quality, Compliance and Rules & domains, each with its own permission and, like the
    // entries of the SEO group, no icon of its own.
    registry.add('adminRoute', GROUP, {
        targets: ['jcontent:89'],
        label: `${NS}:common.navGroup`,
        icon: buttonIcon,
        isSelectable: false,
        requiredPermission: 'jContentAccess',
        requireModuleInstalledOnSite: MODULE
    });
    // The Page quality report lists the audits editors ran from the drawer, for whoever may open
    // jContent on the site, like the compliance report beside it.
    registry.add('adminRoute', 'contentGovernancePageQuality', {
        targets: [`jcontent-${GROUP}:10`],
        label: `${NS}:audit.dashboard.navLabel`,
        isSelectable: true,
        requiredPermission: 'jContentAccess',
        requireModuleInstalledOnSite: MODULE,
        render: () => <PageQualityRoute/>
    });
    // What the site rules found, such as a site that serves no llms.txt: rules that judge the whole site, which the
    // drawer of a page never shows. Beside Page quality, for whoever may open jContent on the site; a site
    // administrator runs the site rules there.
    registry.add('adminRoute', 'contentGovernanceSiteQuality', {
        targets: [`jcontent-${GROUP}:20`],
        label: `${NS}:site.navLabel`,
        isSelectable: true,
        requiredPermission: 'jContentAccess',
        requireModuleInstalledOnSite: MODULE,
        render: () => <SiteQualityRoute/>
    });
    registry.add('adminRoute', 'contentGovernanceCompliance', {
        targets: [`jcontent-${GROUP}:30`],
        label: `${NS}:compliance.dashboard.navLabel`,
        isSelectable: true,
        requiredPermission: 'jContentAccess',
        requireModuleInstalledOnSite: MODULE,
        render: () => <ComplianceRoute/>
    });

    // How the site arranges the domains, the subdomains and the rules of the drawer, and which ones and which
    // panels it switches off: site administrators only, beside the other site reports of Additional.
    registry.add('adminRoute', 'contentGovernanceRules', {
        targets: [`jcontent-${GROUP}:40`],
        label: `${NS}:rulesScreen.navLabel`,
        isSelectable: true,
        requiredPermission: 'site-admin',
        requireModuleInstalledOnSite: MODULE,
        render: () => <RulesRoute/>
    });
    // The defaults of every site, in the tree of the system site: server administrators only.
    registry.add('adminRoute', 'contentGovernanceDefaultRules', {
        targets: ['administration-server-configuration:70'],
        label: `${NS}:rulesScreen.defaultsNavLabel`,
        icon: buttonIcon,
        isSelectable: true,
        requiredPermission: 'admin',
        render: () => <DefaultRulesRoute/>
    });

    // The BotRank connection: site administrators only, since the BotRank binding spends the customer's
    // organisation key.
    registry.add('adminRoute', 'contentGovernanceSettings', {
        targets: ['administration-sites:95'],
        label: `${NS}:settings.navLabel`,
        icon: buttonIcon,
        isSelectable: true,
        requiredPermission: 'site-admin',
        requireModuleInstalledOnSite: MODULE,
        render: () => <SettingsRoute/>
    });
}

export default async function registerContentGovernance() {
    await registerTranslations();
    register();
}
