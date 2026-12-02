import {languageDisplayName} from './locale';

/**
 * Module servlet and asset URLs under Jahia's context path, which is empty at the web root and
 * "/jahia" (or any other prefix) when Jahia is deployed under a path.
 */
export const moduleUrl = path => `${globalThis.contextJsParameters?.contextPath || ''}/modules/content-governance${path}`;

/** Page Builder URL of a page: the jContent pages route, under the context path. */
export const pageBuilderUrl = (path, siteKey, language) => {
    const relative = path.slice(`/sites/${siteKey}`.length).split('/').map(encodeURIComponent).join('/');
    return `${globalThis.contextJsParameters?.contextPath || ''}/jahia/jcontent/${siteKey}/${language}/pages${relative}`;
};

/** The hosts that a server names itself by when it renders a page for itself, and that no browser of an editor opens. */
const LOCAL_HOSTS = new Set(['localhost', '127.0.0.1', '[::1]', '0.0.0.0']);

/**
 * An address of the page that the browser of the editor can open. The render of the server gives the scheme, the
 * host and the port of the request it made to itself, such as `http://localhost:8080`: the browser opens the same
 * path on the host of jContent instead. A relative address resolves against `base`.
 *
 * Example: `http://localhost/files/live/sites/luxe/files/home.jpg` opens as
 * `https://catelyn.example/files/live/sites/luxe/files/home.jpg` from `https://catelyn.example/jahia/jcontent/…`.
 *
 * @param {?string} address the address, as the page writes it
 * @param {string} [base] the address that a relative address resolves against, the location of jContent by default
 * @returns {?string} the address to open, or the address itself when it does not parse
 */
export function openableUrl(address, base = globalThis.location?.href) {
    if (!address) {
        return address;
    }
    try {
        const url = new URL(address, base);
        if (LOCAL_HOSTS.has(url.hostname) && globalThis.location?.origin) {
            const here = new URL(globalThis.location.origin);
            url.protocol = here.protocol;
            url.hostname = here.hostname;
            // Setting the host alone keeps the port of the render, such as 8080
            url.port = here.port;
        }
        return url.href;
    } catch {
        return address;
    }
}

/** A language code's name in the editor's language (`fr` in English: "French"), else the code. */
export const languageName = (code, uiLanguage) => languageDisplayName(code, uiLanguage);
