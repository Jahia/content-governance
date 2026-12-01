import {createContext} from 'react';

/**
 * Marks an element of the page, in the page under edit or in the preview, and answers whether the page has it:
 * `byLocator(selector)` by its CSS selector, and `byText(words)` by the words it holds. The Page quality section
 * gives it to every tab, so that a finding of any rule with a locator or a quote offers "Highlight on the page".
 */
export const HighlightContext = createContext(null);
