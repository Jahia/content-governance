import { describe, expect, it } from "vitest";
import { checkTree, defaultTab, domainTabs, OTHER, sections, type TreeNode } from "./domains.ts";
import { groupByRule } from "./groupIssues.ts";
import type { Issue, Rule } from "./model.ts";

const level = (path: string, rank: number | null, title = path) => ({
  name: path.split("/").pop() ?? path,
  path,
  rank,
  title,
});

const rule = (uuid: string, ...levels: ReturnType<typeof level>[]): Rule => ({
  uuid,
  nodeType: "contentgovernance:regexpRule",
  scope: "MAIN_RESOURCE",
  domain: levels.length > 0 ? { path: levels.at(-1)?.path ?? "", levels } : null,
  checks: [{ id: "match", severity: "MAJOR", label: null }],
});

const issue = (ruleUuid: string, severity = "MAJOR", checkId = "match"): Issue => ({
  ruleUuid,
  checkId,
  severity,
  ruleFailed: false,
  message: "",
  path: "/sites/digitall/home",
  target: { nodeUuid: null, property: null, selector: null },
});

const seo = level("seo", 1, "SEO");
const accessibility = level("accessibility", 0, "Accessibility");
const forms = level("accessibility/forms", 1, "Forms");
const media = level("accessibility/media", 0, "Media");
const rules = [
  rule("sitemap", seo),
  rule("axe", accessibility),
  rule("labels", accessibility, forms),
  rule("captions", accessibility, media),
  rule("about"),
];

describe("domainTabs", () => {
  it("makes one tab for each folder of the first level, in the order of the folders, Other last", () => {
    const tabs = domainTabs(rules, [issue("sitemap", "MINOR"), issue("labels"), issue("about")]);

    expect(tabs.map((tab) => [tab.key, tab.title, tab.major, tab.minor])).toEqual([
      ["accessibility", "Accessibility", 1, 0],
      ["seo", "SEO", 0, 1],
      [OTHER, undefined, 1, 0],
    ]);
    expect(tabs[0].rules.map((r) => r.uuid)).toEqual(["axe", "labels", "captions"]);
  });

  it("puts the issues of a rule it does not know under Other", () => {
    const tabs = domainTabs([rule("sitemap", seo)], [issue("gone")]);

    expect(tabs.map((tab) => [tab.key, tab.issues.length])).toEqual([
      ["seo", 0],
      [OTHER, 1],
    ]);
  });

  it("opens the first tab with a major issue, else the first with an issue", () => {
    expect(defaultTab(domainTabs(rules, [issue("sitemap"), issue("axe", "MINOR")]))?.key).toBe(
      "seo",
    );
    expect(defaultTab(domainTabs(rules, [issue("sitemap", "MINOR")]))?.key).toBe("seo");
    expect(defaultTab(domainTabs(rules, []))?.key).toBe("accessibility");
  });
});

describe("sections", () => {
  it("makes a section for a folder at any depth, titled with the titles of its path", () => {
    const labels = level("accessibility/forms/labels", 0, "Labels");
    const deep = level("accessibility/forms/labels/aria", 0, "ARIA");
    const nested = [
      ...rules,
      rule("names", accessibility, forms, labels),
      rule("roles", accessibility, forms, labels, deep),
    ];
    const issues = [issue("roles"), issue("labels"), issue("names", "MINOR")];
    const result = sections(nested, groupByRule(["labels", "names", "roles"], issues));

    expect(
      result.map((section) =>
        section.kind === "folder"
          ? [section.title, section.rules.map((r) => r.ruleUuid)]
          : [section.key],
      ),
    ).toEqual([
      ["Forms", ["labels"]],
      ["Forms › Labels", ["names"]],
      ["Forms › Labels › ARIA", ["roles"]],
    ]);
  });

  it("makes a section for each folder of the second level, then one for each rule of the tab", () => {
    const issues = [issue("axe"), issue("labels", "MINOR"), issue("captions"), issue("labels")];
    const result = sections(rules, groupByRule(["axe", "labels", "captions"], issues));

    expect(
      result.map((section) =>
        section.kind === "folder"
          ? [section.key, section.major, section.minor, section.rules.map((r) => r.ruleUuid)]
          : [section.key],
      ),
    ).toEqual([
      ["accessibility/media", 1, 0, ["captions"]],
      ["accessibility/forms", 1, 1, ["labels"]],
      ["axe"],
    ]);
  });
});

/** The tree as nested arrays: a folder by its title, a check by its key and counts. */
const shape = (nodes: readonly TreeNode[]): unknown[] =>
  nodes.map((node) =>
    node.kind === "folder"
      ? [node.title, node.major, node.minor, shape(node.children)]
      : [node.key, node.major, node.minor],
  );

describe("checkTree", () => {
  const accessibilityTab = (issues: Issue[]) =>
    domainTabs(rules, issues).find((tab) => tab.key === "accessibility");

  it("nests the folders under the tab, at any depth, with the checks right in each folder", () => {
    const labels = level("accessibility/forms/labels", 0, "Labels");
    const tab = domainTabs(
      [...rules, rule("names", accessibility, forms, labels)],
      [issue("names"), issue("labels", "MINOR")],
    ).find((candidate) => candidate.key === "accessibility");

    expect(shape(checkTree(tab!, { empty: false }))).toEqual([
      [
        "Forms",
        1,
        1,
        [
          ["Labels", 1, 0, [["names/match", 1, 0]]],
          ["labels/match", 0, 1],
        ],
      ],
    ]);
  });

  it("shows the checks that found nothing only when asked, after those with issues", () => {
    const tab = accessibilityTab([issue("captions", "MINOR")])!;

    expect(shape(checkTree(tab, { empty: false }))).toEqual([
      ["Media", 0, 1, [["captions/match", 0, 1]]],
    ]);
    expect(shape(checkTree(tab, { empty: true }))).toEqual([
      ["Media", 0, 1, [["captions/match", 0, 1]]],
      ["Forms", 0, 0, [["labels/match", 0, 0]]],
      ["axe/match", 0, 0],
    ]);
  });

  it("puts the checks with major issues first, then minor ones, then the order of the rules", () => {
    const two = {
      ...rule("two", accessibility),
      checks: [
        { id: "a", severity: "MINOR", label: null },
        { id: "b", severity: "MAJOR", label: null },
      ],
    };
    const tab = domainTabs(
      [rule("one", accessibility), two],
      [issue("two", "MINOR", "a"), issue("two", "MAJOR", "b")],
    )[0];

    expect(shape(checkTree(tab, { empty: true }))).toEqual([
      ["two/b", 1, 0],
      ["two/a", 0, 1],
      ["one/match", 0, 0],
    ]);
  });

  it("keeps the issues of a check that its rule no longer enables, in the folder of its rule", () => {
    const tab = accessibilityTab([issue("labels", "MAJOR", "gone")])!;

    expect(shape(checkTree(tab, { empty: false }))).toEqual([
      ["Forms", 1, 0, [["labels/gone", 1, 0]]],
    ]);
  });
});
