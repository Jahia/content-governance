import {asRoot, gqlOk} from '../support/cg';

/**
 * The checks that run in the editor's browser (axe-core, ecodesign), on every page of the testbed's sites
 * (tests/testbed/README.md): the drawer audits each page, as an editor opens it, and stores the audit. The
 * testbed then records the stored audits (`node testbed.mjs record --drawer`). Not part of the suite: its
 * specPattern leaves this folder out. Run it with ../testbed/README.md, "The checks of the browser".
 */

const BUTTON = 'Content governance';
const DRAWER = 'dialog[aria-labelledby="content-governance-drawer-title"]';
const PAGES = `query P($path: String!) { jcr { nodeByPath(path: $path) {
    descendants(typesFilter: {types: ["jnt:page"]}) { nodes { path } } } } }`;

/** The sites and the language whose pages the drawer audits: the default language of each. */
const SITES = [{key: 'digitall', language: 'en'}, {key: 'luxe', language: 'en'}];

describe('Testbed - the checks of the browser on Digitall and Luxe', () => {
    beforeEach(() => {
        // jContent's own error when the drawer resizes the page under edit, which the other specs ignore too
        cy.on('uncaught:exception', error => !(error.message.includes('offsetWidth')
            && String(error.stack).includes('/modules/jcontent/')));
        cy.intercept('POST', '**/modules/graphql*', req => {
            const operations = Array.isArray(req.body) ? req.body : [req.body];
            if (operations.some(operation => operation?.operationName === 'ContentGovernanceSaveAudit')) {
                req.alias = 'saveAudit';
            }
        });
    });

    SITES.forEach(({key, language}) => {
        it(`audits every page of ${key} in ${language} in the drawer`, () => {
            gqlOk(asRoot(), PAGES, {path: `/sites/${key}/home`}).then(data => {
                const nodes = (data.jcr as {nodeByPath: {descendants: {nodes: {path: string}[]}}}).nodeByPath.descendants.nodes;
                const pages = ['home', ...nodes.map(node => node.path.slice(`/sites/${key}/`.length))];
                cy.login();
                pages.forEach(page => {
                    // The tab keeps the drawer open from one page to the next (drawerMemory.js), and reopens it
                    // after the button shows: each page starts with the drawer closed, and the button opens it
                    cy.clearAllSessionStorage();
                    cy.visit(`/jahia/jcontent/${key}/${language}/pages/${page}`);
                    cy.contains('button', BUTTON, {timeout: 30000}).click();
                    cy.get(DRAWER).contains('button', 'Run again', {timeout: 180000}).should('not.be.disabled').click();
                    cy.wait('@saveAudit', {timeout: 180000});
                });
                cy.logout();
            });
        });
    });
});
