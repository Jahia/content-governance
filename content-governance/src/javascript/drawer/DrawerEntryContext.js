import React from 'react';

/**
 * What the drawer hands to the entries of other modules: `{path, language, findings, actions, panels}`. The
 * findings are as `entryFindings` builds them (drawer/findings.js), the actions are the registry entries of
 * `findingActions` (drawer/entries.js), and the panels are the keys of the panels that the drawer can open on
 * the page. Outside the drawer, there is none.
 *
 * The cards of the drawer also read `ruleOf(id)`, the rule of the site with the fields of `contentRules`,
 * `previewDocument()`, the document of the preview of the page, which a fixer receives, `fixers`, the fixers
 * that the user may run on the page (`availableFixers`), and `onEdit(contentId)`, which opens Content Editor.
 */
export const DrawerEntryContext = React.createContext({
    path: '',
    language: '',
    findings: [],
    actions: [],
    panels: [],
    fixers: [],
    ruleOf: () => undefined,
    previewDocument: () => null,
    onEdit: null
});
