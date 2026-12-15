import { describe, expect, it } from "vitest";
import { checkTree, defaultTab, domainTabs, OTHER, type TreeNode, treeKeys } from "./domains.ts";
import type { Issue, Rule } from "./model.ts";

const level = (path: string, rank: number | null, title = path) => ({
  name: path.split("/").pop() ?? path,
  path,
  rank,
  title,
});

const rule = (uuid: string, ...levels: ReturnType<typeof level>[]): Rule => ({
  uuid,
  nodeType: "contentgovernance:readabilityRule",
  scope: "MAIN_RESOURCE",
  title: uuid,
  domain: levels.length > 0 ? { path: levels.at(-1)?.path ?? "", levels } : null,
  checks: [{ id: "longSentences", severity: "MAJOR", label: null }],
});

const issue = (ruleUuid: string, severity = "MAJOR", checkId = "longSentences"): Issue => ({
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

const counts = (entries: Record<string, [number, number]>) =>
  new Map(Object.entries(entries).map(([key, [major, minor]]) => [key, { major, minor }]));

describe("domainTabs", () => {
  it("makes one tab for each folder of the first level, in the order of the folders, Other last", () => {
    const tabs = domainTabs(
      rules,
      [issue("sitemap", "MINOR"), issue("labels"), issue("about")],
      counts({ accessibility: [1, 0], seo: [0, 1], [OTHER]: [1, 0] }),
    );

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

  it("takes the counts of a tab from the API, zero when it has none", () => {
    const tabs = domainTabs(rules, [issue("sitemap")], counts({ seo: [3, 2] }));

    expect(tabs.map((tab) => [tab.key, tab.major, tab.minor])).toEqual([
      ["accessibility", 0, 0],
      ["seo", 3, 2],
      [OTHER, 0, 0],
    ]);
  });

  it("opens the first tab with a major issue, else the first with an issue", () => {
    expect(
      defaultTab(
        domainTabs(
          rules,
          [issue("sitemap"), issue("axe", "MINOR")],
          counts({ seo: [1, 0], accessibility: [0, 1] }),
        ),
      )?.key,
    ).toBe("seo");
    expect(
      defaultTab(domainTabs(rules, [issue("sitemap", "MINOR")], counts({ seo: [0, 1] })))?.key,
    ).toBe("seo");
    expect(defaultTab(domainTabs(rules, []))?.key).toBe("accessibility");
  });
});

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
          ["Labels", 1, 0, [["names/longSentences", 1, 0]]],
          ["labels/longSentences", 0, 1],
        ],
      ],
    ]);
  });

  it("shows the checks that found nothing only when asked, after those with issues", () => {
    const tab = accessibilityTab([issue("captions", "MINOR")])!;

    expect(shape(checkTree(tab, { empty: false }))).toEqual([
      ["Media", 0, 1, [["captions/longSentences", 0, 1]]],
    ]);
    expect(shape(checkTree(tab, { empty: true }))).toEqual([
      ["Media", 0, 1, [["captions/longSentences", 0, 1]]],
      ["Forms", 0, 0, [["labels/longSentences", 0, 0]]],
      ["axe/longSentences", 0, 0],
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
      ["one/longSentences", 0, 0],
    ]);
  });
});

describe("treeKeys", () => {
  const labels = level("accessibility/forms/labels", 0, "Labels");
  const tree = checkTree(
    domainTabs(
      [...rules, rule("names", accessibility, forms, labels)],
      [issue("names"), issue("labels", "MINOR")],
    ).find((tab) => tab.key === "accessibility")!,
    { empty: false },
  );

  it("lists every folder and every check with an issue, at any depth", () => {
    expect(treeKeys(tree)).toEqual([
      "accessibility/forms",
      "accessibility/forms/labels",
      "names/longSentences",
      "labels/longSentences",
    ]);
    expect(
      treeKeys(checkTree(domainTabs(rules, [issue("captions", "MINOR")])[0], { empty: true })),
    ).toEqual(["accessibility/media", "captions/longSentences", "accessibility/forms"]);
  });

  it("leaves out the rows under a closed folder, whatever their own state", () => {
    expect(treeKeys(tree, (key) => key !== "accessibility/forms")).toEqual(["accessibility/forms"]);
    expect(treeKeys(tree, (key) => key !== "accessibility/forms/labels")).toEqual([
      "accessibility/forms",
      "accessibility/forms/labels",
      "labels/longSentences",
    ]);
  });
});
