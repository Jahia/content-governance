import { enabledChecks, type ForeignIssue, type ForeignRule, issue, type Page } from "./page.ts";

const MAX_ISSUES = 100;
const NOT_TEXT = new Set(["SCRIPT", "STYLE", "NOSCRIPT", "TEMPLATE"]);
const ATTRIBUTES = ["alt", "title", "placeholder", "aria-label"];
// The marker of a missing key in a JSP view of Jahia.
const MISSING_KEY = /\?\?\?([^?\s]{1,200})\?\?\?/;
const KEY = /^[a-z][\w-]*(?:[.:][\w-]+)+$/;

/** The technical key that a text shows in place of a label, or null for a text that is not one. */
export function rawKey(text: string): string | null {
  const value = text.trim();
  const missing = MISSING_KEY.exec(value);
  if (missing) {
    return missing[1] ?? null;
  }
  if (value.length > 120 || !KEY.test(value)) {
    return null;
  }
  // A key has a namespace, a camelCase or an underscore, which a domain name or a file name has not.
  const segments = value.split(/[.:]/).slice(1);
  return value.includes(":") || segments.some((segment) => /[A-Z_]/.test(segment)) ? value : null;
}

/** The labels of the templates that show their key to visitors. */
export function runTemplateLabels(rule: ForeignRule, page: Page): ForeignIssue[] {
  if (!enabledChecks(rule).includes("rawI18nKeys") || !page.doc.body) {
    return [];
  }
  const issues: ForeignIssue[] = [];
  const walker = page.doc.createTreeWalker(page.doc.body, NodeFilter.SHOW_TEXT);
  for (let node = walker.nextNode(); node && issues.length < MAX_ISSUES; node = walker.nextNode()) {
    const parent = node.parentElement;
    const key = parent && !NOT_TEXT.has(parent.tagName) ? rawKey(node.textContent ?? "") : null;
    if (parent && key) {
      issues.push(issue(rule, "rawI18nKeys", page, { key }, parent));
    }
  }
  for (const element of page.doc.body.querySelectorAll(
    ATTRIBUTES.map((name) => `[${name}]`).join(","),
  )) {
    for (const name of ATTRIBUTES) {
      const key = rawKey(element.getAttribute(name) ?? "");
      if (key && issues.length < MAX_ISSUES) {
        issues.push(issue(rule, "rawI18nKeys", page, { key }, element));
      }
    }
  }
  return issues;
}
