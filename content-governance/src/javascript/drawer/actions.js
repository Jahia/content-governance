/**
 * Which actions a finding of the drawer offers. The field "Fixed by" of its rule (`fixer`) names who fixes the
 * finding, and so picks the kinds of action. The data that the finding carries then decides each action.
 *
 * | Fixed by      | Actions                                                                       |
 * | ------------- | ----------------------------------------------------------------------------- |
 * | editor        | Highlight, Edit, the actions of other modules (Fix with the assistant), fixes |
 * | developer     | Highlight, Copy for a developer                                               |
 * | administrator | Open the screen that fixes the finding                                        |
 *
 * Example: `geo.llmsPresent` is fixed by an administrator, so its finding offers "Open Llms.txt" and no AI fix.
 */

export const EDITOR = 'editor';
export const DEVELOPER = 'developer';
export const ADMINISTRATOR = 'administrator';

const NONE = {highlight: false, edit: false, others: false, fixers: false, copy: false, open: false};

/** The kinds of action of each role. `others` are the actions that other modules add, such as Fix with the assistant. */
const BY_FIXER = {
    [EDITOR]: {...NONE, highlight: true, edit: true, others: true, fixers: true},
    [DEVELOPER]: {...NONE, highlight: true, copy: true},
    [ADMINISTRATOR]: {...NONE, open: true}
};

/**
 * Who fixes the findings of a rule: its "Fixed by", or an editor for a rule with none, such as a rule that the
 * catalog of the site does not hold.
 *
 * @param {?{fixer: ?string}} rule the rule, with the fields of the GraphQL field `contentRules`
 * @returns {string} `editor`, `developer` or `administrator`
 */
export const fixerOf = rule => (Object.hasOwn(BY_FIXER, rule?.fixer ?? '') ? rule.fixer : EDITOR);

/**
 * The kinds of action that a finding of a rule may offer.
 *
 * @param {?object} rule the rule
 * @returns {{highlight: boolean, edit: boolean, others: boolean, fixers: boolean, copy: boolean, open: boolean}}
 */
export const actionsOf = rule => BY_FIXER[fixerOf(rule)];

const filled = text => (typeof text === 'string' && text.trim() !== '' ? text : null);

/**
 * The words of the page that an occurrence quotes, which Highlight looks for when the occurrence has no locator:
 * the wording that an AI review quotes, or the sentence of a long sentence.
 *
 * @param {?{values: ?object}} item the occurrence
 * @returns {?string} the words, or null
 */
export const quoteOf = item => filled(item?.values?.wording) || filled(item?.values?.sentence);

/**
 * The content item and the property that hold an occurrence, which Edit opens, or null when the finding does not
 * name both.
 *
 * @param {?{contentId: ?string, property: ?string}} item the occurrence
 * @returns {?{contentId: string, property: string}} the target of Edit
 */
export const editTargetOf = item => (item?.contentId && item?.property ? {contentId: item.contentId, property: item.property} : null);

/**
 * The text that "Copy for a developer" copies: the rule, the page, then the locator, the text and the context of
 * each occurrence that has them.
 *
 * @param {{rule: string, title: string, path: string, language: string, items: Array<object>}} finding the finding
 * @param {function(string): string} label the label of a line: `rule`, `page`, `locator`, `text` or `context`
 * @returns {string} the note, one fact per line
 */
export function developerNote({rule, title, path, language, items}, label) {
    const named = title ? `${rule} (${title})` : rule;
    const lines = [`${label('rule')}: ${named}`, `${label('page')}: ${path} (${language})`];
    (items || []).forEach((item, index) => {
        const facts = [['locator', item.locator], ['text', item.text], ['context', item.context]]
            .filter(([, value]) => filled(value))
            .map(([key, value]) => `   ${label(key)}: ${value}`);
        if (facts.length > 0) {
            lines.push(`${index + 1}.`, ...facts);
        }
    });
    return lines.join('\n');
}
