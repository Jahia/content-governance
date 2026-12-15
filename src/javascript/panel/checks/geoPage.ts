import {
  enabledChecks,
  type ForeignIssue,
  type ForeignCheckGroup,
  issue,
  type Page,
} from "./page.ts";

const DATE_TAGS = [
  "meta[property='article:modified_time']",
  "meta[property='og:updated_time']",
  "meta[name='last-modified' i]",
  "meta[name='dcterms.modified' i]",
  "[itemprop='dateModified']",
].join(",");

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

export function runGeoPage(group: ForeignCheckGroup, page: Page): ForeignIssue[] {
  const issues: ForeignIssue[] = [];
  if (enabledChecks(group).includes("dateModified") && !publishesDate(page.doc)) {
    issues.push(issue(group, "dateModified", page, {}));
  }
  return issues;
}
