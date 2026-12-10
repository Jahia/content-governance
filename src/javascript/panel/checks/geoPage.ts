import {
  enabledChecks,
  type ForeignIssue,
  type ForeignRule,
  issue,
  type Page,
  setting,
} from "./page.ts";

const DATE_TAGS = [
  "meta[property='article:modified_time']",
  "meta[property='og:updated_time']",
  "meta[name='last-modified' i]",
  "meta[name='dcterms.modified' i]",
  "[itemprop='dateModified']",
].join(",");

/** The words of an HTML document as the server sends it, before any script runs. */
export function initialWords(html: string): number {
  const doc = new DOMParser().parseFromString(html, "text/html");
  doc.querySelectorAll("script, style, noscript, template").forEach((element) => element.remove());
  return (doc.body?.textContent ?? "").split(/\s+/).filter((word) => /[\p{L}\p{N}]/u.test(word))
    .length;
}

const hasKey = (json: unknown, key: string): boolean =>
  Array.isArray(json)
    ? json.some((item) => hasKey(item, key))
    : !!json &&
      typeof json === "object" &&
      Object.entries(json).some(([name, value]) => name === key || hasKey(value, key));

function publishesDate(doc: Document): boolean {
  if (doc.querySelector(DATE_TAGS)) {
    return true;
  }
  return [...doc.querySelectorAll("script")].some((script) => {
    if (script.type.toLowerCase() !== "application/ld+json") {
      return false;
    }
    try {
      return hasKey(JSON.parse(script.textContent ?? ""), "dateModified");
    } catch {
      return false;
    }
  });
}

/** What an assistant that crawls the page reads: the text of the HTML from the server, and its date. */
export async function runGeoPage(rule: ForeignRule, page: Page): Promise<ForeignIssue[]> {
  const checks = enabledChecks(rule);
  const issues: ForeignIssue[] = [];
  if (checks.includes("contentInInitialHtml")) {
    const response = await fetch(page.url, { credentials: "include" });
    if (!response.ok) {
      throw new Error(`The page answered ${response.status}`);
    }
    const words = initialWords(await response.text());
    const min = setting(rule, "minWords", 50);
    if (words < min) {
      issues.push(issue(rule, "contentInInitialHtml", page, { words, min }));
    }
  }
  if (checks.includes("dateModified") && !publishesDate(page.doc)) {
    issues.push(issue(rule, "dateModified", page, {}));
  }
  return issues;
}
