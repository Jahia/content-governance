import {
  enabledChecks,
  type ForeignIssue,
  type ForeignRule,
  issue,
  opening,
  type Page,
} from "./page.ts";

const primary = (language: string) => language.toLowerCase().split(/[-_]/)[0] ?? "";

/** The checks of the HTML of the whole page: one h1, and the language of the page. */
export function runPageHtml(rule: ForeignRule, page: Page): ForeignIssue[] {
  const checks = enabledChecks(rule);
  const issues: ForeignIssue[] = [];
  if (checks.includes("headingH1Multiple")) {
    const headings = [...page.doc.querySelectorAll("h1")];
    for (const heading of headings.slice(1)) {
      issues.push(
        issue(
          rule,
          "headingH1Multiple",
          page,
          { count: headings.length, html: opening(heading) },
          heading,
        ),
      );
    }
  }
  const root = page.doc.documentElement;
  const lang = root.getAttribute("lang")?.trim() ?? "";
  if (
    checks.includes("pageLanguageMismatch") &&
    lang &&
    page.language &&
    primary(lang) !== primary(page.language)
  ) {
    issues.push(issue(rule, "pageLanguageMismatch", page, { lang, expected: page.language }, root));
  }
  return issues;
}
