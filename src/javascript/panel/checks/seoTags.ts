import { enabledChecks, type ForeignIssue, type ForeignRule, issue, type Page } from "./page.ts";

const OPEN_GRAPH = ["og:title", "og:description", "og:type", "og:image", "og:url"];

// The properties that a search engine needs for a rich result of a schema.org type; one of each group is enough.
const REQUIRED: Record<string, string[][]> = {
  Product: [["name"], ["offers", "review", "aggregateRating"]],
  Event: [["name"], ["startDate"], ["location"]],
  Recipe: [["name"], ["image"]],
  JobPosting: [
    ["title"],
    ["description"],
    ["datePosted"],
    ["hiringOrganization"],
    ["jobLocation", "applicantLocationRequirements"],
  ],
  FAQPage: [["mainEntity"]],
  QAPage: [["mainEntity"]],
  BreadcrumbList: [["itemListElement"]],
  ItemList: [["itemListElement"]],
  LocalBusiness: [["name"], ["address"]],
  Review: [["author"], ["itemReviewed"], ["reviewRating"]],
  VideoObject: [["name"], ["thumbnailUrl"], ["uploadDate"]],
  Course: [["name"], ["description"]],
  ImageObject: [["contentUrl"]],
};

type Missing = { type: string; properties: string };

/** The groups of required properties that the nodes of a JSON-LD block lack. */
export function missingProperties(json: unknown): Missing[] {
  const missing: Missing[] = [];
  const visit = (node: unknown) => {
    if (Array.isArray(node)) {
      node.forEach(visit);
      return;
    }
    if (!node || typeof node !== "object") {
      return;
    }
    const record = node as Record<string, unknown>;
    if (record["@graph"]) {
      visit(record["@graph"]);
    }
    const types = ([] as unknown[]).concat(record["@type"] ?? []);
    for (const type of types) {
      const name = String(type).replace(/^.*[/#:]/, "");
      for (const group of REQUIRED[name] ?? []) {
        if (!group.some((property) => record[property] !== undefined && record[property] !== "")) {
          missing.push({ type: name, properties: group.join(" | ") });
        }
      }
    }
  };
  visit(json);
  return missing;
}

const meta = (doc: Document, attribute: string, name: string) =>
  [...doc.querySelectorAll(`meta[${attribute}]`)].find(
    (tag) => tag.getAttribute(attribute)?.toLowerCase() === name,
  );

/** The tags of the head that search engines and social networks read. */
export function runSeoTags(rule: ForeignRule, page: Page): ForeignIssue[] {
  const checks = enabledChecks(rule);
  const { doc } = page;
  const issues: ForeignIssue[] = [];
  const robots = meta(doc, "name", "robots");
  const directives = robots?.getAttribute("content")?.toLowerCase() ?? "";
  if (robots && checks.includes("indexable") && /\bnoindex\b|\bnone\b/.test(directives)) {
    issues.push(issue(rule, "indexable", page, { robots: directives }, robots));
  }
  if (robots && checks.includes("followLinks") && /\bnofollow\b|\bnone\b/.test(directives)) {
    issues.push(issue(rule, "followLinks", page, { robots: directives }, robots));
  }
  if (checks.includes("openGraph")) {
    for (const tag of OPEN_GRAPH) {
      const value = meta(doc, "property", tag)?.getAttribute("content")?.trim() ?? "";
      if (!value) {
        issues.push(issue(rule, "openGraph", page, { problem: "missing", tag }));
      } else if (tag === "og:url" && !/^https?:\/\//i.test(value)) {
        issues.push(issue(rule, "openGraph", page, { problem: "relativeUrl", tag, value }));
      }
    }
  }
  if (checks.includes("canonical")) {
    const canonical = [...doc.querySelectorAll("link[rel]")].find(
      (link) =>
        link.getAttribute("rel")?.toLowerCase().split(/\s+/).includes("canonical") &&
        link.getAttribute("href")?.trim(),
    );
    if (!canonical) {
      issues.push(issue(rule, "canonical", page, {}));
    }
  }
  const blocks = [...doc.querySelectorAll("script")].filter(
    (script) => script.type.toLowerCase() === "application/ld+json",
  );
  if (checks.includes("structuredData") && blocks.length === 0) {
    issues.push(issue(rule, "structuredData", page, {}));
  }
  if (checks.includes("structuredDataValid")) {
    for (const block of blocks) {
      let json: unknown;
      try {
        json = JSON.parse(block.textContent ?? "");
      } catch (error) {
        issues.push(
          issue(
            rule,
            "structuredDataValid",
            page,
            {
              problem: "notParsed",
              message: (error as Error).message,
            },
            block,
          ),
        );
        continue;
      }
      for (const missing of missingProperties(json)) {
        issues.push(
          issue(
            rule,
            "structuredDataValid",
            page,
            { problem: "missingProperties", ...missing },
            block,
          ),
        );
      }
    }
  }
  return issues;
}
