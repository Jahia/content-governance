import { describe, expect, it } from "vitest";
import { type CheckNode, checkTree, defaultTab, domainTabs, treeKeys } from "./domains.ts";
import type { CheckGroup, Domain, Issue, Severity } from "./model.ts";

const domain = (name: string, rank: number | null, title = name): Domain => ({ name, rank, title });

const group = (uuid: string, of: Domain): CheckGroup => ({
  uuid,
  nodeType: "contentgovernance:readability",
  title: uuid,
  domain: of,
  checks: [{ id: "longSentences", label: null }],
});

const issue = (
  groupUuid: string,
  severity: Severity = "MAJOR",
  checkId = "longSentences",
): Issue => ({
  groupUuid,
  checkId,
  severity,
  groupFailed: false,
  message: "",
  path: "/sites/digitall/home",
  target: { nodeUuid: null, property: null, language: null, selector: null },
});

const seo = domain("seo", 1, "SEO");
const accessibility = domain("accessibility", 0, "Accessibility");
const groups = [group("sitemap", seo), group("axe", accessibility), group("labels", accessibility)];

const counts = (entries: Record<string, [number, number]>) =>
  new Map(Object.entries(entries).map(([key, [major, minor]]) => [key, { major, minor }]));

describe("domainTabs", () => {
  it("makes one tab for each domain, in the order of the domains", () => {
    const tabs = domainTabs(
      groups,
      [issue("sitemap", "MINOR"), issue("labels")],
      counts({ accessibility: [1, 0], seo: [0, 1] }),
    );

    expect(tabs.map((tab) => [tab.key, tab.title, tab.major, tab.minor])).toEqual([
      ["accessibility", "Accessibility", 1, 0],
      ["seo", "SEO", 0, 1],
    ]);
    expect(tabs[0].groups.map((r) => r.uuid)).toEqual(["axe", "labels"]);
    expect(tabs[0].issues.map((r) => r.groupUuid)).toEqual(["labels"]);
  });

  it("merges the groups of two sites in a domain of the same name", () => {
    const tabs = domainTabs([group("site", domain("seo", 1, "SEO")), group("system", seo)], []);

    expect(tabs.map((tab) => [tab.key, tab.groups.length])).toEqual([["seo", 2]]);
  });

  it("takes the counts of a tab from the API, zero when it has none", () => {
    const tabs = domainTabs(groups, [issue("sitemap")], counts({ seo: [3, 2] }));

    expect(tabs.map((tab) => [tab.key, tab.major, tab.minor])).toEqual([
      ["accessibility", 0, 0],
      ["seo", 3, 2],
    ]);
  });

  it("opens the first tab with a major issue, else the first with an issue", () => {
    expect(
      defaultTab(
        domainTabs(
          groups,
          [issue("sitemap"), issue("axe", "MINOR")],
          counts({ seo: [1, 0], accessibility: [0, 1] }),
        ),
      )?.key,
    ).toBe("seo");
    expect(
      defaultTab(domainTabs(groups, [issue("sitemap", "MINOR")], counts({ seo: [0, 1] })))?.key,
    ).toBe("seo");
    expect(defaultTab(domainTabs(groups, []))?.key).toBe("accessibility");
  });
});

const shape = (nodes: readonly CheckNode[]): unknown[] =>
  nodes.map((node) => [node.key, node.major, node.minor]);

describe("checkTree", () => {
  const accessibilityTab = (issues: Issue[]) =>
    domainTabs(groups, issues).find((tab) => tab.key === "accessibility");

  it("shows the checks that found nothing only when asked, after those with issues", () => {
    const tab = accessibilityTab([issue("labels", "MINOR")])!;

    expect(shape(checkTree(tab, { empty: false }))).toEqual([["labels/longSentences", 0, 1]]);
    expect(shape(checkTree(tab, { empty: true }))).toEqual([
      ["labels/longSentences", 0, 1],
      ["axe/longSentences", 0, 0],
    ]);
  });

  it("puts the checks with major issues first, then minor ones, then the order of the groups", () => {
    const two = {
      ...group("two", accessibility),
      checks: [
        { id: "a", label: null },
        { id: "b", label: null },
      ],
    };
    const tab = domainTabs(
      [group("one", accessibility), two],
      [issue("two", "MINOR", "a"), issue("two", "MAJOR", "b")],
    )[0];

    expect(shape(checkTree(tab, { empty: true }))).toEqual([
      ["two/b", 1, 0],
      ["two/a", 0, 1],
      ["one/longSentences", 0, 0],
    ]);
  });
});

describe("treeKeys", () => {
  it("lists every check with an issue", () => {
    const tab = domainTabs(groups, [issue("labels", "MINOR")])[0];

    expect(treeKeys(checkTree(tab, { empty: true }))).toEqual(["labels/longSentences"]);
  });
});
