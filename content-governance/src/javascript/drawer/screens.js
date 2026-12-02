/**
 * The screens of jContent that fix the findings of the rules that an administrator fixes, by the key of the route of
 * each screen. Other modules give these screens: the module robots gives Additional › SEO › Robots.txt, and the
 * module llms gives Llms.txt beside it. A rule with no screen here offers no Open.
 */
const SCREENS = {
    'geo.robotsPresent': 'siteSettingsSeo/robots',
    'geo.namedInRobots': 'siteSettingsSeo/robots',
    'geo.llmsPresent': 'siteSettingsSeo/llms',
    'geo.llmsLinksPublished': 'siteSettingsSeo/llms'
};

/**
 * The screen that fixes the findings of a rule, as the drawer opens it.
 *
 * @param {string} rule the id of the rule, such as `geo.llmsPresent`
 * @param {function(string): ?object} routeOf the registry entry of the route of a key (`adminRoute`), or undefined
 *     when no module registers it
 * @param {{site: string, language: string}} where the site and the language of the page
 * @returns {?{key: string, label: string, url: string, permission: ?string, module: ?string}} the screen: its key,
 *     its label (a translation key or a text), its address in jContent, and the permission and the module that it
 *     needs on the site; null for a rule with no screen, or a screen that no module registers
 */
export function screenOf(rule, routeOf, {site, language}) {
    const key = Object.hasOwn(SCREENS, rule ?? '') ? SCREENS[rule] : null;
    const route = key ? routeOf(key) : null;
    if (!route || !site) {
        return null;
    }
    const contextPath = globalThis.contextJsParameters?.contextPath || '';
    return {
        key,
        label: route.label || key,
        url: `${contextPath}/jahia/jcontent/${site}/${language}/apps/${key}`,
        permission: route.requiredPermission || null,
        module: typeof route.requireModuleInstalledOnSite === 'string' ? route.requireModuleInstalledOnSite : null
    };
}
