import { describe, expect, it } from "vitest";
import { countsByDomain, domainColumns } from "./domainColumns.ts";
import { OTHER, tabKeys } from "./domains.ts";
import type { Issue, Rule } from "./model.ts";

const level = (path: string, rank: number) => ({
  name: path,
  path,
  rank,
  title: path.toUpperCase(),
});

const rule = (uuid: string, domain?: ReturnType<typeof level>): Rule => ({
  uuid,
  nodeType: "contentgovernance:regexpRule",
  scope: "MAIN_RESOURCE",
  title: uuid,
  advice: null,
  domain: domain ? { path: domain.path, levels: [domain] } : null,
  checks: [{ id: "match", severity: "MAJOR", label: null }],
});

const issue = (ruleUuid: string, severity = "MAJOR"): Issue => ({
  ruleUuid,
  checkId: "match",
  severity,
  ruleFailed: false,
  message: "",
  path: "/sites/digitall/home",
  target: { nodeUuid: null, property: null, selector: null },
});

const rules = [rule("sitemap", level("seo", 1)), rule("axe", level("a11y", 0)), rule("about")];

describe("domainColumns", () => {
  it("makes one column for each domain, in the order of the domains, even with no issue", () => {
    expect(domainColumns(rules, []).map((column) => [column.key, column.title])).toEqual([
      ["a11y", "A11Y"],
      ["seo", "SEO"],
    ]);
  });

  it("adds Other last when an issue falls outside every domain", () => {
    const columns = domainColumns(rules, [issue("about"), issue("gone")]);

    expect(columns.map((column) => column.key)).toEqual(["a11y", "seo", OTHER]);
  });
});

describe("countsByDomain", () => {
  it("counts the issues of each domain that holds one", () => {
    const counts = countsByDomain(tabKeys(rules), [
      issue("sitemap"),
      issue("sitemap", "MINOR"),
      issue("gone", "MINOR"),
    ]);

    expect(Object.fromEntries(counts)).toEqual({
      seo: { major: 1, minor: 1 },
      [OTHER]: { major: 0, minor: 1 },
    });
  });
});
