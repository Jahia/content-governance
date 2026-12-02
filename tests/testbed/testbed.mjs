#!/usr/bin/env node
/**
 * The testbed: what Content Governance answers on the demo sites Digitall and Luxe, recorded once as the
 * known results (known-results/), then compared on every later run. Real content, real templates and the
 * real server: what the unit tests and the fixtures of the Cypress suite cannot show. A refactor that
 * changes no feature leaves every file the same.
 *
 *   node testbed.mjs setup      imports Digitall and Luxe (provisioning-testbed.yml) and adds terms to their content rules
 *   node testbed.mjs reset      deletes both sites, for a fresh setup
 *   node testbed.mjs verify     compares what the Jahia answers now with known-results/, exit 1 on a difference
 *   node testbed.mjs record     writes what the Jahia answers now into known-results/
 *
 * Options: --drawer (the checks of the browser too, from the audits that ../cypress/testbed/drawer.testbed.ts
 * stores), --only <prefix> (a file of known-results/ whose name starts with it, such as pages/luxe), --url,
 * --password (default JAHIA_URL and SUPER_USER_PASSWORD, else http://localhost:8080 and root1234).
 *
 * It reads, except for two writes that the screens make too: the run of the site rules (stored as the last
 * run) and the GEO reads that store what they find (sitemap). Node 22, no dependency.
 */
import {execFileSync} from 'node:child_process';
import {existsSync} from 'node:fs';
import {mkdir, readFile, readdir, rm, writeFile} from 'node:fs/promises';
import {dirname, join, relative} from 'node:path';
import {fileURLToPath} from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const KNOWN = join(HERE, 'known-results');

const SITES = [
    {key: 'digitall', languages: ['en', 'fr', 'de']},
    {key: 'luxe', languages: ['en', 'fr']}
];

// ---------------------------------------------------------------------------------------------------------
// The values that change from one run to the next with no change of the module: when a run happened, how long
// it took. Each is replaced with a mark that says it was there, so that its absence still shows.

const VOLATILE_KEYS = new Set(['ranAt', 'auditedAt', 'checkedAt', 'scannedAt', 'generatedAt', 'startedAt', 'finishedAt',
    'durationMs', 'elapsedMs', 'tookMs', 'lastRun', 'nextRun']);

const TIMESTAMP = /^\d{4}-\d\d-\d\dT\d\d:\d\d/;

/** The place of an element among its siblings, which follows the order of a list of the repository. */
const POSITION = /:nth-(child|of-type)\(\d+\)/g;

function normalize(value, key) {
    if ((key === 'locator' || key === 'selector') && typeof value === 'string') {
        return value.replace(POSITION, ':nth-$1(n)');
    }
    const isTime = typeof key === 'string' && key.endsWith('At') && typeof value === 'string' && TIMESTAMP.test(value);
    if (isTime || (VOLATILE_KEYS.has(key) && value !== null && value !== undefined)) {
        return '<volatile>';
    }
    if (Array.isArray(value)) {
        return value.map(item => normalize(item));
    }
    if (value && typeof value === 'object') {
        return Object.fromEntries(Object.keys(value).sort().map(k => [k, normalize(value[k], k)]));
    }
    // The drawer numbers the runs of its preview (?pageAuditRun=1), which the HTML that axe-core quotes keeps
    if (typeof value === 'string' && value.includes('pageAuditRun=')) {
        value = value.replace(/pageAuditRun=\d+/g, 'pageAuditRun=n');
    }
    // GraphQL gives some values as JSON in a string (values of a result): read them, so they sort and diff too
    if (typeof value === 'string' && /^[[{]/.test(value)) {
        try {
            return {'<json>': normalize(JSON.parse(value))};
        } catch {
            return value;
        }
    }
    return value;
}

/**
 * Arrays of objects in a canonical order. Some lists follow the order of a query of the repository, which
 * an import of the same site does not keep (the companies of Digitall). The order that the drawer shows is
 * its own, and the Cypress suite checks it.
 */
function sortArrays(value) {
    if (Array.isArray(value)) {
        const items = value.map(sortArrays);
        return items.every(item => item && typeof item === 'object') ?
            items.map(item => [JSON.stringify(item), item]).sort(([a], [b]) => a.localeCompare(b)).map(([, item]) => item) :
            items;
    }
    if (value && typeof value === 'object') {
        return Object.fromEntries(Object.entries(value).map(([k, v]) => [k, sortArrays(v)]));
    }
    return value;
}

const UUID = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g;
// 32 hexadecimal digits with no other one around them: an identifier without its dashes
const COMPACT_UUID = /(?<![0-9a-f])[0-9a-f]{32}(?![0-9a-f])/g;
const NODES_BY_ID = `query ($uuids: [String!]!) { jcr { nodesById(uuids: $uuids) { uuid path } } }`;

/**
 * Each identifier of a node, inside a text too, as the path of the node: an import of Luxe gives its nodes new
 * identifiers, and the example glossary of the module is a new node on each setup. An identifier of no node of
 * the edit workspace reads <uuid>.
 */
async function withPaths(value) {
    // An id that starts with an identifier is escaped in a CSS selector when the identifier starts with a digit
    // (#\\37 e56c79c-...), with one backslash more for each level of JSON that holds it. Some views also use an
    // identifier without its dashes (#masterslider8ae2ef0e6ef74770a828df21de09e74e).
    const json = (JSON.stringify(value) ?? 'null').replace(/(?:\\\\)+3(\d) /g, '$1')
        .replace(COMPACT_UUID, hex => `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`);
    const uuids = [...new Set(json.match(UUID) || [])];
    const paths = new Map();
    for (const uuid of uuids) {
        // One by one: nodesById fails as a whole when one identifier is of no node
        const found = await gql(NODES_BY_ID, {uuids: [uuid]});
        paths.set(uuid, found?.jcr?.nodesById?.[0]?.path);
    }
    return JSON.parse(json.replace(UUID, uuid => (paths.get(uuid) ? `node:${paths.get(uuid)}` : '<uuid>'))
        // A text that the server cut ends in the middle of an identifier
        .replace(/[0-9a-f]{8}-[0-9a-f-]{0,27}…/g, '<uuid>…'));
}

/** A result as known-results/ keeps it. */
const stable = async value => sortArrays(normalize(await withPaths(value)));

// ---------------------------------------------------------------------------------------------------------
// Jahia

const args = process.argv.slice(2);
const option = name => {
    const at = args.indexOf(`--${name}`);
    return at === -1 ? undefined : args[at + 1];
};
const BASE = (option('url') || process.env.JAHIA_URL || 'http://localhost:8080').replace(/\/$/, '');
const PASSWORD = option('password') || process.env.SUPER_USER_PASSWORD || 'root1234';
const AUTH = `Basic ${Buffer.from(`root:${PASSWORD}`).toString('base64')}`;
const ORIGIN = new URL(BASE).origin;

async function gql(query, variables = {}) {
    const res = await fetch(`${BASE}/modules/graphql`, {
        method: 'POST',
        headers: {Authorization: AUTH, Origin: ORIGIN, 'Content-Type': 'application/json'},
        body: JSON.stringify({query, variables})
    });
    if (!res.ok) {
        throw new Error(`GraphQL answered ${res.status}`);
    }
    const body = await res.json();
    // An error is a result too: a refusal or a failure that a refactor brings shows as a difference
    return body.errors ? {data: body.data, errors: body.errors.map(error => error.message)} : body.data;
}

/** A browser session of root with the token of the CSRF guard, as the drawer calls the servlets (guardedFetch.js). */
async function browserSession() {
    const login = await fetch(`${BASE}/cms/login`, {
        method: 'POST',
        headers: {'Content-Type': 'application/x-www-form-urlencoded'},
        body: new URLSearchParams({username: 'root', password: PASSWORD, restMode: 'true'}),
        redirect: 'manual'
    });
    const cookie = (login.headers.getSetCookie?.() || []).map(set => set.split(';')[0]).join('; ');
    if (!cookie.includes('JSESSIONID')) {
        throw new Error(`The sign-in of root failed (${login.status})`);
    }
    const script = await (await fetch(`${BASE}/modules/CsrfServlet`, {headers: {Cookie: cookie}})).text();
    const match = /var\s+[\w$]+\s*=\s*'([A-Za-z][A-Za-z0-9_-]*)'\s*,\s*[\w$]+\s*=\s*'([A-Za-z0-9-]{8,})'/.exec(script);
    const guard = match ? {[match[1]]: match[2]} : {};
    return {
        async post(path, body) {
            const res = await fetch(`${BASE}/modules/content-governance${path}`, {
                method: 'POST',
                headers: {
                    Cookie: cookie, Origin: ORIGIN, 'Content-Type': 'application/json', 'X-Requested-With': 'XMLHttpRequest',
                    'Sec-Fetch-Site': 'same-origin', ...guard
                },
                body: JSON.stringify(body),
                redirect: 'manual'
            });
            const text = await res.text();
            try {
                return {status: res.status, body: JSON.parse(text)};
            } catch {
                return {status: res.status, body: text.slice(0, 200)};
            }
        },
        async close() {
            await fetch(`${BASE}/cms/logout`, {headers: {Cookie: cookie}, redirect: 'manual'});
        }
    };
}

// ---------------------------------------------------------------------------------------------------------
// What is recorded: one file per name

const RESULT_FIELDS = `ruleId passed values findings { ruleId severity text context locator values contentId property }`;

const RULES = `query ($siteKey: String!, $language: String) { contentGovernance {
    contentDomains(siteKey: $siteKey, language: $language) { id label panel subdomains { id label help } }
    contentRules(siteKey: $siteKey, language: $language) { id subdomain checkType evaluator runtime title { form text }
        label advice severity enabled fixer unit minimum maximum trigger siteRule }
} }`;

const PAGES = `query ($path: String!) { jcr { nodeByPath(path: $path) {
    descendants(typesFilter: {types: ["jnt:page"]}) { nodes { path } } } } }`;

const CHECK_PAGE = `query ($path: String!, $language: String!) { contentGovernance {
    checkPage(path: $path, language: $language) { path results { ${RESULT_FIELDS} } } } }`;

const SCAN_SITE = `query ($siteKey: String!, $language: String!) { complianceScan { scanSite(siteKey: $siteKey, language: $language, uiLanguage: "en") {
    siteKey language status scannedPages scannedContents skippedLocations truncated
    glossaries { path uuid title termCount }
    terms { ruleId term folder glossaryPath reason alternative uses locations }
    locations { path uuid name kind typeLabel issueCount issues { nodePath nodeUuid nodeName nodeType propertyName propertyLabel
        ruleId severity folder term matchedText before after reason alternative glossaryPath } }
} } }`;

const RUN_SITE_RULES = `mutation ($siteKey: String!) { contentGovernance { runSiteRules(siteKey: $siteKey) { ranAt results { ${RESULT_FIELDS} } } } }`;

const PAGE_AUDITS = `query ($path: String!, $language: String!) { contentGovernance {
    pageAudits(path: $path, language: $language) { results } } }`;

/**
 * The results of the checks of the browser in the last audit that the drawer stored for a page
 * (../cypress/testbed/drawer.testbed.ts): axe-core and ecodesign. The Web Vitals are timings of the editor's
 * browser, never the same twice; the results of the server are in pages/ already.
 */

/**
 * The criteria of ecodesign that read the markup of the page. The others (page weight, requests, fonts, formats
 * and sizes of the images, third parties, heavy assets) count what the browser loaded, which its cache and
 * the timing of lazy loading change from one audit to the next; lazy loading counts the images of a carousel
 * that the page renders at that moment (the newsroom of Digitall).
 */
const MARKUP_CRITERIA = new Set(['ecodesign.domSize', 'ecodesign.imageDimensions', 'ecodesign.autoplay']);

/**
 * The HTML that axe-core quotes, without its inline styles: a script of the page animates some of them (the
 * parallax of Digitall). A style ends at a quote that ends the attribute, not at the quotes of a url("...").
 */
const STYLE = / style="(?:[^"]|"(?!\s|>|\/>|$))*(?:"(?=\s|>|\/>|$)|$)/g;

function withoutStyles(value, key) {
    if (key === 'html' && typeof value === 'string') {
        return value.replace(STYLE, '');
    }
    if (Array.isArray(value)) {
        return value.map(item => withoutStyles(item));
    }
    if (value && typeof value === 'object') {
        return Object.fromEntries(Object.entries(value).map(([k, v]) => [k, withoutStyles(v, k)]));
    }
    return value;
}

/** The part of the results of the browser that two audits of the same page give the same. */
function browserResults(results) {
    const ecodesign = results.ecodesign;
    const kept = {
        a11y: results.a11y ?? null,
        ecodesign: ecodesign ? {
            criteria: (ecodesign.criteria || []).filter(criterion => MARKUP_CRITERIA.has(criterion.key)),
            recommendations: (ecodesign.recommendations || []).filter(rec => MARKUP_CRITERIA.has(rec.key))
        } : null
    };
    return withoutStyles(kept);
}

async function drawerAudit(path, language) {
    const audits = await gql(PAGE_AUDITS, {path, language});
    const last = audits?.contentGovernance?.pageAudits?.[0];
    if (!last) {
        return {error: 'no audit stored: run ../cypress/testbed/drawer.testbed.ts first'};
    }
    return browserResults(JSON.parse(last.results));
}

/** The sites and the language of the pages that the drawer audits, as drawer.testbed.ts audits them. */
const DRAWER_LANGUAGE = 'en';

// The GEO reads of the repository; runScan fetches every published page over HTTP and is left out
const GEO_ACTIONS = ['sitemap', 'languages', 'schema', 'guestVisibility'];

const RATE_WAIT_MS = 30_000;
const RATE_GIVE_UP_MS = 11 * 60_000;

/**
 * A GEO read through the servlet. sitemap and guestVisibility are rate limited (SiteScanServlet: 30 calls of a
 * user in 10 minutes), and one run makes 10: a refusal is waited out, never recorded as a known result.
 */
async function geoRead(action, path, language) {
    const started = Date.now();
    for (;;) {
        const session = await browserSession();
        const answer = await session.post('/geo/site-scan', {action, path, language}).finally(() => session.close());
        if (answer.status !== 429) {
            return answer;
        }
        if (Date.now() - started > RATE_GIVE_UP_MS) {
            throw new Error(`${action} of ${path} stays rate limited`);
        }
        console.log(`  ${action} of ${path} (${language}) is rate limited: waiting ${RATE_WAIT_MS / 1000} s...`);
        await new Promise(resolve => setTimeout(resolve, RATE_WAIT_MS));
    }
}

/** Yields [name, producer] for each file of known-results/. */
async function* probes() {
    for (const site of SITES) {
        const home = `/sites/${site.key}/home`;
        const found = await gql(PAGES, {path: home});
        const pages = [home, ...(found?.jcr?.nodeByPath?.descendants?.nodes || []).map(node => node.path)].sort();
        for (const language of site.languages) {
            yield [`rules/${site.key}-${language}`, () => gql(RULES, {siteKey: site.key, language})];
            for (const path of pages) {
                const name = path.slice(`/sites/${site.key}/`.length).replaceAll('/', '~');
                yield [`pages/${site.key}/${language}/${name}`, () => gql(CHECK_PAGE, {path, language})];
            }
            yield [`compliance/${site.key}-${language}`, () => gql(SCAN_SITE, {siteKey: site.key, language})];
            for (const action of GEO_ACTIONS) {
                yield [`geo/${site.key}-${language}-${action}`, () => geoRead(action, home, language)];
            }
        }
        yield [`site-rules/${site.key}`, () => gql(RUN_SITE_RULES, {siteKey: site.key})];
        if (args.includes('--drawer')) {
            for (const path of pages) {
                const name = path.slice(`/sites/${site.key}/`.length).replaceAll('/', '~');
                yield [`drawer/${site.key}/${DRAWER_LANGUAGE}/${name}`, () => drawerAudit(path, DRAWER_LANGUAGE)];
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------
// Setup: the sites of provisioning-testbed.yml, and terms that their content uses, so that the compliance scan
// has something to find

const LUXE_JAR = 'https://devtools.jahia.com/nexus/content/groups/public/org/jahia/modules/luxe-prepackaged-website/1.1.0/luxe-prepackaged-website-1.1.0.jar';

/** Superlatives that a brand team would rather avoid, which the content of the demo sites uses. */
const TERMS = {
    en: {leading: 'leading*', unique: 'unique*', innovative: 'innovati*', exclusive: 'exclusive*'},
    fr: {meilleur: 'meilleur*', exclusif: 'exclusi*', unique: 'unique*'}
};

const ADD_TERMS = `mutation ($parent: String!, $children: [InputJCRNode]) { jcr {
    addNode(parentPathOrId: $parent, name: "testbed-terms", primaryNodeType: "jnt:contentFolder", children: $children) { uuid }
} }`;
const DELETE = `mutation ($path: String!) { jcr { deleteNode(pathOrId: $path) } }`;
const EXISTS = `query ($path: String!) { jcr { nodeByPath(path: $path) { uuid } } }`;

async function provision() {
    const cache = join(HERE, '.cache');
    const jar = join(cache, 'luxe-prepackaged-website-1.1.0.jar');
    await mkdir(cache, {recursive: true});
    if (!existsSync(jar)) {
        console.log('Downloading the export of Luxe...');
        const res = await fetch(LUXE_JAR);
        if (!res.ok) {
            throw new Error(`${LUXE_JAR} answered ${res.status}`);
        }
        await writeFile(jar, Buffer.from(await res.arrayBuffer()));
    }
    // The export of the site is a zip in a zip in the jar
    execFileSync('unzip', ['-o', '-q', jar, 'META-INF/prepackagedSites/luxe.zip', '-d', cache]);
    execFileSync('unzip', ['-o', '-q', join(cache, 'META-INF/prepackagedSites/luxe.zip'), 'luxe.zip', '-d', cache]);

    const exists = async path => Boolean((await gql(EXISTS, {path}))?.jcr?.nodeByPath);
    if (!(await exists('/modules/content-governance'))) {
        throw new Error('Content Governance is not deployed: run ../local.run.sh first, or deploy the jars of the build');
    }
    const present = [];
    for (const site of SITES) {
        if (await exists(`/sites/${site.key}`)) {
            present.push(site.key);
        }
    }
    if (present.length === SITES.length) {
        console.log(`${present.join(' and ')} exist: kept as they are (delete both for fresh ones)`);
    } else if (present.length > 0) {
        // The manifest imports both: delete the one left, or the other is imported a second time
        throw new Error(`Only ${present.join(', ')} exists: delete it, then run setup again`);
    } else {
        console.log('Provisioning Digitall and Luxe (provisioning-testbed.yml), a few minutes...');
        const form = new FormData();
        form.append('script', new Blob([await readFile(join(HERE, 'provisioning-testbed.yml'))], {type: 'text/yaml'}));
        form.append('file', new Blob([await readFile(join(cache, 'luxe.zip'))]), 'luxe.zip');
        const res = await fetch(`${BASE}/modules/api/provisioning`, {method: 'POST', headers: {Authorization: AUTH}, body: form});
        if (!res.ok) {
            throw new Error(`The provisioning answered ${res.status}: ${(await res.text()).slice(0, 300)}`);
        }
    }
    for (const site of SITES) {
        if (!(await exists(`/sites/${site.key}`))) {
            throw new Error(`The site ${site.key} was not imported: read the log of Jahia`);
        }
        const folder = `/sites/${site.key}/contents/testbed-terms`;
        if (await exists(folder)) {
            await gql(DELETE, {path: folder});
        }
        const children = site.languages.filter(language => TERMS[language]).flatMap(language =>
            Object.entries(TERMS[language]).map(([name, pattern]) => ({
                name: `${name}-${language}`, primaryNodeType: 'ccs:contentRule', mixins: ['ccsmix:patternCheck'], properties: [
                    {name: 'ruleId', value: `testbed.${name}-${language}`},
                    {name: 'checkType', value: 'PATTERN'},
                    {name: 'severity', value: 'moderate'},
                    {name: 'kind', value: 'forbidden'},
                    {name: 'pattern', value: pattern},
                    {name: 'matchMode', value: 'term'},
                    {name: 'ruleLanguage', value: language},
                    {name: 'advice', value: 'Say what makes it so instead.', language: 'en'}
                ]
            })));
        const added = await gql(ADD_TERMS, {parent: `/sites/${site.key}/contents`, children});
        if (added?.errors) {
            throw new Error(`The terms of ${site.key} were refused: ${added.errors.join('; ')}`);
        }
    }
    // Page Builder writes the areas that a page lacks the first time it shows the page (Digitall's investors
    // pages): render each page once in edit mode, so that they exist before a result is recorded, whether or
    // not an editor or drawer.testbed.ts opens the page later
    for (const site of SITES) {
        const home = `/sites/${site.key}/home`;
        const found = await gql(PAGES, {path: home});
        const pages = [home, ...(found?.jcr?.nodeByPath?.descendants?.nodes || []).map(node => node.path)];
        for (const language of site.languages) {
            for (const path of pages) {
                const res = await fetch(`${BASE}/cms/editframe/default/${language}${path}.html?redirect=false`, {headers: {Authorization: AUTH}});
                if (!res.ok) {
                    throw new Error(`The edit frame of ${path} in ${language} answered ${res.status}`);
                }
            }
        }
    }
    console.log('The testbed is ready: node testbed.mjs verify');
}

/** Deletes both sites, through the service of the sites of Jahia, as @jahia/cypress deletes one. */
async function reset() {
    const groovy = `import org.jahia.services.sites.JahiaSitesService
def sites = JahiaSitesService.getInstance()
${JSON.stringify(SITES.map(site => site.key))}.each { key -> def site = sites.getSiteByKey(key); if (site != null) { sites.removeSite(site) } }
`;
    const form = new FormData();
    form.append('script', new Blob(['- executeScript: "testbed-reset.groovy"\n'], {type: 'text/yaml'}));
    form.append('file', new Blob([groovy]), 'testbed-reset.groovy');
    const res = await fetch(`${BASE}/modules/api/provisioning`, {method: 'POST', headers: {Authorization: AUTH}, body: form});
    if (!res.ok) {
        throw new Error(`The provisioning answered ${res.status}: ${(await res.text()).slice(0, 300)}`);
    }
    console.log(`Deleted ${SITES.map(site => site.key).join(' and ')}: node testbed.mjs setup imports them again`);
}

// ---------------------------------------------------------------------------------------------------------
// Record and verify

const fileOf = name => join(KNOWN, `${name}.json`);
const text = value => `${JSON.stringify(value, null, 2)}\n`;

/** The first paths where two values differ, at most `limit`. */
function differences(before, after, path = '$', out = [], limit = 8) {
    if (out.length >= limit) {
        return out;
    }
    if (JSON.stringify(before) === JSON.stringify(after)) {
        return out;
    }
    if (before && after && typeof before === 'object' && typeof after === 'object' && Array.isArray(before) === Array.isArray(after)) {
        const keys = Array.isArray(before) ?
            [...new Array(Math.max(before.length, after.length)).keys()] :
            [...new Set([...Object.keys(before), ...Object.keys(after)])];
        keys.forEach(key => differences(before[key], after[key], `${path}${Array.isArray(before) ? `[${key}]` : `.${key}`}`, out, limit));
        return out;
    }
    out.push(`${path}: ${JSON.stringify(before)?.slice(0, 120)} -> ${JSON.stringify(after)?.slice(0, 120)}`);
    return out;
}

async function listKnown(dir = KNOWN) {
    const entries = await readdir(dir, {withFileTypes: true}).catch(() => []);
    const files = await Promise.all(entries.map(entry => (entry.isDirectory() ?
        listKnown(join(dir, entry.name)) :
        [relative(KNOWN, join(dir, entry.name)).replace(/\.json$/, '')])));
    return files.flat();
}

async function main() {
    const mode = args[0];
    if (mode === 'setup') {
        await provision();
        return;
    }
    if (mode === 'reset') {
        await reset();
        return;
    }
    if (!['record', 'verify'].includes(mode)) {
        console.error('Usage: node testbed.mjs setup|reset|record|verify [--only <prefix>] [--url <jahia>] [--password <root>]');
        process.exit(2);
    }
    const only = option('only') || '';
    const seen = new Set();
    const changed = [];
    let count = 0;
    for await (const [name, produce] of probes()) {
        if (!name.startsWith(only)) {
            continue;
        }
        seen.add(name);
        count++;
        const now = await stable(await produce());
        if (mode === 'record') {
            await mkdir(dirname(fileOf(name)), {recursive: true});
            await writeFile(fileOf(name), text(now));
            continue;
        }
        const known = await readFile(fileOf(name), 'utf8').then(JSON.parse, () => undefined);
        if (known === undefined) {
            changed.push({name, lines: ['no known result: run record']});
        } else if (text(known) !== text(now)) {
            changed.push({name, lines: differences(known, now)});
        }
    }
    const gone = (await listKnown()).filter(name => name.startsWith(only) && !seen.has(name)
        && (args.includes('--drawer') || !name.startsWith('drawer/')));
    if (mode === 'record') {
        await Promise.all(gone.map(name => rm(fileOf(name))));
        console.log(`Recorded ${count} results in ${relative(process.cwd(), KNOWN)}${gone.length ? `, removed ${gone.length}` : ''}.`);
        return;
    }
    gone.forEach(name => changed.push({name, lines: ['known, but no longer produced (a page or a site is gone)']}));
    changed.forEach(({name, lines}) => console.log(`✖ ${name}\n${lines.map(line => `    ${line}`).join('\n')}`));
    console.log(`${count - changed.length} of ${count} results as known${changed.length ? `, ${changed.length} different` : ''}.`);
    process.exitCode = changed.length ? 1 : 0;
}

await main();
