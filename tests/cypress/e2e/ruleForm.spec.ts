import {addNodeTree, asRoot, createTestSite, deleteTestSite, gqlOk} from '../support/cg';

type CheckType = 'PATTERN' | 'AI' | 'CODE';

const RULE = 'ccs:contentRule';
/** The fields of every rule, by the name that jContent gives a field: its type, then its property. */
const COMMON = ['ruleId', 'checkType', 'label', 'enabled', 'severity', 'blocking', 'fixer', 'advice', 'title', 'sites']
    .map(field => `${RULE}_${field}`);
const SUBDOMAIN = `${RULE}_subdomain`;
/** The fields of each check type, the fields of its groups left out. */
const FIELDS: Record<CheckType, string[]> = {
    PATTERN: ['kind', 'pattern', 'matchMode', 'ruleLanguage'].map(field => `ccsmix:patternCheck_${field}`),
    AI: ['ccsmix:aiCheck_minimum', 'ccsmix:aiCheck_view'],
    CODE: ['ccsmix:codeCheck_evaluator']
};
const LIMITS = ['unit', 'minimum', 'maximum'].map(field => `ccsmix:codeLimits_${field}`);
const REPLACEMENT = ['replacement', 'replacementForms'].map(field => `ccsmix:patternReplacement_${field}`);
/** The optional groups of a pattern rule, each a switch of its form. */
const SWITCHES = ['ccsmix:patternForms', 'ccsmix:patternExamples', 'ccsmix:patternDecision'];
const SCORE_LABELS = 'ccsmix:scoreLabels_valueLabels';
const CHECK_TYPE = `${RULE}_checkType`;
const EDITOR = '[aria-labelledby="dialog-content-editor"]';
const TREE = '/sites/systemsite/contents/content-governance';

/**
 * The form of a content rule in jContent shows the fields of its check type only: each check type keeps its
 * fields on a mixin of jmix:dynamicFieldset, which the choice of the check type adds, and a group of fields that
 * only some rules use, such as the limits of a code rule, is on a mixin of its own. The optional groups of a pattern
 * rule are switches. A field whose value code sets is hidden. The rules are rules of the site: a seeded rule lives in the tree of the system site, which every site
 * reads, so a test opens it and saves nothing.
 */
describe('Content Governance - the form of a content rule', () => {
    const siteKey = 'cg-rule-form';
    const folder = `/sites/${siteKey}/contents/brand-rules`;

    /**
     * Opens the editor of a node in jContent, as a link to the node in edit does, or the form that creates a
     * content rule in a folder.
     */
    const openEditor = (path: string, mode: 'edit' | 'create' = 'edit', site = siteKey, newName = 'acme-new'): void => {
        gqlOk(asRoot(), `{ jcr { nodeByPath(path: "${path}") { uuid } } }`).then(data => {
            const uuid: string = data.jcr.nodeByPath.uuid;
            const create = mode === 'create' ? `,contentType:'ccs:contentRule',name:${newName}` : '';
            cy.login();
            cy.visit(`/jahia/jcontent/${site}/en/content-folders/contents#(contentEditor:!((formKey:modal_0,`
                + `isFullscreen:!t,lang:en,mode:${mode},site:${site},uilang:en,uuid:'${uuid}'${create})))`);
        });
        cy.get(EDITOR, {timeout: 30000}).find(`[data-sel-content-editor-field="${CHECK_TYPE}"]`).should('be.visible');
    };

    /** The form shows these fields of the rule, and no other field of a rule type or a rule mixin. */
    const assertFields = (expected: string[]): void => {
        cy.get(EDITOR).find('[data-sel-content-editor-field^="ccs"]').then($fields => {
            const shown = [...$fields].map(field => field.getAttribute('data-sel-content-editor-field'));
            expect([...new Set(shown)].sort()).to.deep.eq([...expected].sort());
        });
    };

    /** The form shows the switches of the optional groups of a pattern rule, or none. */
    const assertSwitches = (shown: boolean): void => {
        SWITCHES.forEach(mixin => {
            cy.get(EDITOR).find(`[data-sel-role-dynamic-fieldset="${mixin}"]`).should(shown ? 'exist' : 'not.exist');
        });
    };

    const assertReadOnly = (field: string, readOnly: boolean): void => {
        cy.get(EDITOR).find(`[data-sel-content-editor-field="${field}"]`)
            .should('have.attr', 'data-sel-content-editor-field-readonly', String(readOnly));
    };

    before(() => {
        createTestSite(siteKey);
        addNodeTree(`/sites/${siteKey}/contents`, {
            name: 'brand-rules', type: 'jnt:contentFolder', children: [{
                name: 'acme-length', primaryNodeType: RULE, mixins: ['ccsmix:codeCheck', 'ccsmix:codeLimits'], properties: [
                    {name: 'ruleId', value: 'acme.length'},
                    {name: 'checkType', value: 'CODE'},
                    {name: 'evaluator', value: 'threshold'},
                    {name: 'subdomain', value: 'seo'},
                    {name: 'unit', value: 'characters'},
                    {name: 'minimum', value: '30'},
                    {name: 'maximum', value: '60'},
                    {name: 'runtime', value: 'server'},
                    {name: 'advice', value: 'Keep the title short.', language: 'en'}
                ]
            }, {
                name: 'acme-logo', primaryNodeType: RULE, mixins: ['ccsmix:codeCheck'], properties: [
                    {name: 'ruleId', value: 'acme.logo'},
                    {name: 'checkType', value: 'CODE'},
                    {name: 'evaluator', value: 'presence'},
                    {name: 'subdomain', value: 'seo'}
                ]
            }, {
                name: 'acme-mail', primaryNodeType: RULE, mixins: ['ccsmix:patternCheck', 'ccsmix:patternReplacement'], properties: [
                    {name: 'ruleId', value: 'acme.mail'},
                    {name: 'checkType', value: 'PATTERN'},
                    {name: 'subdomain', value: 'writing'},
                    {name: 'kind', value: 'replace'},
                    {name: 'pattern', value: 'mail'},
                    {name: 'matchMode', value: 'term'},
                    {name: 'replacement', value: 'e-mail'},
                    {name: 'source', value: 'brand-frame.md'},
                    {name: 'advice', value: 'Write e-mail.', language: 'en'}
                ]
            }, {
                name: 'acme-tone', primaryNodeType: RULE, mixins: ['ccsmix:aiCheck', 'ccsmix:scoreLabels'], properties: [
                    {name: 'ruleId', value: 'acme.tone'},
                    {name: 'checkType', value: 'AI'},
                    {name: 'subdomain', value: 'writing'},
                    {name: 'minimum', value: '80'},
                    {name: 'view', value: 'score'},
                    {name: 'trigger', value: 'manual'},
                    {name: 'valueLabels', value: 'tone: Tone score', language: 'en'},
                    {name: 'advice', value: 'Write in a friendly tone.', language: 'en'}
                ]
            }]
        });
    });

    after(() => deleteTestSite(siteKey));

    beforeEach(() => {
        // jContent's own ResizeObserver reads an unmounted node when the page goes away at sign-out
        // (jcontent 3.7): only that error is ignored, any error of the module still fails the test.
        cy.on('uncaught:exception', error => !(error.message.includes('offsetWidth')
            && String(error.stack).includes('/modules/jcontent/')));
    });

    ([
        ['CODE', 'acme-length', LIMITS],
        ['CODE', 'acme-logo', []],
        ['PATTERN', 'acme-mail', REPLACEMENT],
        ['AI', 'acme-tone', [SCORE_LABELS]]
    ] as [CheckType, string, string[]][]).forEach(([type, name, groups]) => {
        it(`shows the fields of the check type ${type} of ${name} only, with its id and its check type read-only`, () => {
            openEditor(`${folder}/${name}`);
            cy.get(EDITOR).find(`[data-sel-content-editor-field="${CHECK_TYPE}"] .moonstone-dropdown`).should('contain.text',
                {PATTERN: 'Pattern', AI: 'AI', CODE: 'Code'}[type]);
            assertFields([...COMMON, SUBDOMAIN, ...FIELDS[type], ...groups]);
            assertSwitches(type === 'PATTERN');
            assertReadOnly(`${RULE}_ruleId`, true);
            assertReadOnly(CHECK_TYPE, true);
            if (type === 'CODE') {
                assertReadOnly('ccsmix:codeCheck_evaluator', true);
            }
            // A headless run captures the top of the viewport, so the check type goes to the top of the form.
            cy.get(EDITOR).find(`[data-sel-content-editor-field="${CHECK_TYPE}"]`)
                .then($field => $field[0].scrollIntoView({block: 'start'}));
            cy.screenshot(`rule-form-${type}-${name}`, {capture: 'viewport'});
        });
    });

    it('labels the advice of an AI rule Prompt, and shows the value labels only for the view Scores', () => {
        openEditor(`${folder}/acme-tone`);
        cy.get(EDITOR).find(`[data-sel-content-editor-field="${RULE}_advice"]`).should('contain.text', 'Prompt');
        cy.get(EDITOR).find(`[data-sel-content-editor-field="${SCORE_LABELS}"]`).should('be.visible');

        cy.get(EDITOR).find('[data-sel-content-editor-field="ccsmix:aiCheck_view"] .moonstone-dropdown').click();
        cy.get('.moonstone-menu:not(.moonstone-hidden) .moonstone-menuItem[data-value="card"]').click();
        cy.get(EDITOR).find(`[data-sel-content-editor-field="${SCORE_LABELS}"]`).should('not.exist');
    });

    it('shows the replacement of a pattern rule for a term to replace only, and an optional group when its switch is on', () => {
        openEditor(`${folder}/acme-mail`);
        cy.get(EDITOR).find('[data-sel-content-editor-field="ccsmix:patternCheck_kind"] .moonstone-dropdown').click();
        cy.get('.moonstone-menu:not(.moonstone-hidden) .moonstone-menuItem[data-value="forbidden"]').click();
        REPLACEMENT.forEach(field => cy.get(EDITOR).find(`[data-sel-content-editor-field="${field}"]`).should('not.exist'));

        cy.get(EDITOR).find('[data-sel-content-editor-field="ccsmix:patternExamples_wrongExamples"]').should('not.exist');
        cy.get(EDITOR).find('[data-sel-role-dynamic-fieldset="ccsmix:patternExamples"]').click();
        cy.get(EDITOR).find('[data-sel-content-editor-field="ccsmix:patternExamples_wrongExamples"]').should('be.visible');
    });

    it('hides the subdomain of a rule of the tree, which takes the one of its parent', () => {
        openEditor(`${TREE}/geo/seo/seo.title`, 'edit', 'systemsite');
        assertFields([...COMMON, ...FIELDS.CODE, ...LIMITS]);
        assertReadOnly(`${RULE}_ruleId`, true);
    });

    it('creates a rule of the check type PATTERN by default, with its mixin, and its id and its check type editable', () => {
        openEditor(folder, 'create');
        assertFields([...COMMON, SUBDOMAIN, ...FIELDS.PATTERN]);
        assertSwitches(true);
        assertReadOnly(`${RULE}_ruleId`, false);
        assertReadOnly(CHECK_TYPE, false);
        cy.get(EDITOR).find(`[data-sel-content-editor-field="${RULE}_ruleId"] input`).type('acme.new');
        cy.get(EDITOR).find('[data-sel-content-editor-field="ccsmix:patternCheck_pattern"] input').type('synergy');
        cy.get('[data-sel-role="createButton"]').click();
        cy.get('[role="alertdialog"]').should('contain', 'Content successfully created');

        gqlOk(asRoot(), `{ jcr { nodeByPath(path: "${folder}/acme-new") { mixinTypes { name }
            properties(names: ["checkType", "pattern"]) { name value } } } }`).then(data => {
            const node = data.jcr.nodeByPath;
            const values = Object.fromEntries(node.properties.map((p: {name: string; value: string}) => [p.name, p.value]));
            expect(node.mixinTypes.map((m: {name: string}) => m.name)).to.include('ccsmix:patternCheck');
            expect(values).to.deep.eq({checkType: 'PATTERN', pattern: 'synergy'});
        });
    });

    it('shows the fields of another check type when the editor picks it in the form of a new rule', () => {
        openEditor(folder, 'create', siteKey, 'acme-warmth');
        cy.get(EDITOR).find(`[data-sel-content-editor-field="${CHECK_TYPE}"] .moonstone-dropdown`).click();
        cy.get('.moonstone-menu:not(.moonstone-hidden) .moonstone-menuItem[data-value="AI"]').click();
        assertFields([...COMMON, SUBDOMAIN, ...FIELDS.AI]);
        cy.get(EDITOR).find(`[data-sel-content-editor-field="${RULE}_ruleId"] input`).type('acme.warmth');
        cy.get(EDITOR).find('[data-sel-content-editor-field="ccsmix:aiCheck_minimum"] input').type('75');
        cy.get('[data-sel-role="createButton"]').click();
        cy.get('[role="alertdialog"]').should('contain', 'Content successfully created');

        gqlOk(asRoot(), `{ jcr { nodeByPath(path: "${folder}/acme-warmth") { mixinTypes { name }
            properties(names: ["checkType", "minimum"]) { name value } } } }`).then(data => {
            const node = data.jcr.nodeByPath;
            const values = Object.fromEntries(node.properties.map((p: {name: string; value: string}) => [p.name, p.value]));
            expect(node.mixinTypes.map((m: {name: string}) => m.name)).to.include('ccsmix:aiCheck').and.not.include('ccsmix:patternCheck');
            expect(values).to.deep.eq({checkType: 'AI', minimum: '75.0'});
        });
    });
});
