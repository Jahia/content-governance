import { describe, expect, it } from "vitest";
import { countSeverities, groupByContent, groupByRule, inPageOrder } from "./groupIssues.ts";
import type { Issue } from "./model.ts";

const issue = (
  ruleUuid: string,
  checkId: string,
  path: string,
  overrides: Partial<Issue> = {},
): Issue => ({
  ruleUuid,
  checkId,
  severity: "MAJOR",
  ruleFailed: false,
  message: `${checkId} on ${path}`,
  path,
  target: { nodeUuid: null, property: null, selector: null },
  ...overrides,
});

describe("groupByRule", () => {
  it("groups the issues by rule in the order of the rules, then by check", () => {
    const groups = groupByRule(
      ["axe", "readability"],
      [
        issue("readability", "longSentences", "/sites/digitall/home"),
        issue("axe", "linkName", "/sites/digitall/home"),
        issue("axe", "imageAlt", "/sites/digitall/home/about"),
        issue("axe", "linkName", "/sites/digitall/home/about"),
      ],
    );

    expect(groups.map((rule) => [rule.ruleUuid, rule.major])).toEqual([
      ["axe", 3],
      ["readability", 1],
    ]);
    expect(
      groups[0].checks.map((check) => [check.checkId, check.issues.map((i) => i.path)]),
    ).toEqual([
      ["linkName", ["/sites/digitall/home", "/sites/digitall/home/about"]],
      ["imageAlt", ["/sites/digitall/home/about"]],
    ]);
  });

  it("puts the rules and the checks with a major issue first", () => {
    const groups = groupByRule(
      ["axe", "readability"],
      [
        issue("axe", "colorContrast", "/a", { severity: "MINOR" }),
        issue("axe", "colorContrast", "/b", { severity: "MINOR" }),
        issue("readability", "longSentences", "/a"),
        issue("axe", "imageAlt", "/a"),
      ],
    );

    expect(groups.map((rule) => rule.ruleUuid)).toEqual(["axe", "readability"]);
    expect(groups[0].checks.map((check) => check.checkId)).toEqual(["imageAlt", "colorContrast"]);

    const minorOnly = groupByRule(
      ["axe", "readability"],
      [
        issue("axe", "colorContrast", "/a", { severity: "MINOR" }),
        issue("readability", "longSentences", "/a"),
      ],
    );
    expect(minorOnly.map((rule) => rule.ruleUuid)).toEqual(["readability", "axe"]);
  });

  it("puts a rule that the list of rules does not name last", () => {
    const groups = groupByRule(
      ["axe"],
      [issue("other", "x", "/a"), issue("axe", "imageAlt", "/b")],
    );

    expect(groups.map((rule) => rule.ruleUuid)).toEqual(["axe", "other"]);
  });

  it("returns no group when there is no issue", () => {
    expect(groupByRule(["axe"], [])).toEqual([]);
  });
});

describe("groupByContent", () => {
  it("puts the issues of every rule and every property of one content together, major first", () => {
    const description = { nodeUuid: "page", property: "jcr:description", selector: null };
    const groups = groupByContent(
      ["readability", "length", "axe"],
      [
        issue("length", "tooLong", "/home", { target: description, severity: "MINOR" }),
        issue("axe", "imageAlt", "/home", {
          target: { nodeUuid: "teaser", property: null, selector: "img" },
        }),
        issue("readability", "longSentences", "/home", {
          target: { nodeUuid: "page", property: "jcr:title", selector: null },
        }),
      ],
    );

    expect(groups.map((group) => [group.nodeUuid, group.major, group.minor])).toEqual([
      ["page", 1, 1],
      ["teaser", 1, 0],
    ]);
    expect(groups[0].issues.map((i) => i.checkId)).toEqual(["longSentences", "tooLong"]);
  });

  it("puts an issue with no content with the main resource", () => {
    const groups = groupByContent(
      [],
      [
        issue("axe", "imageAlt", "/home", {
          target: { nodeUuid: null, property: null, selector: "img" },
        }),
        issue("length", "tooShort", "/home", {
          target: { nodeUuid: "page", property: "jcr:title", selector: null },
        }),
      ],
      "page",
    );

    expect(groups.map((group) => [group.nodeUuid, group.issues.length])).toEqual([["page", 2]]);
  });

  it("keeps apart the same content seen from two main resources", () => {
    const target = { nodeUuid: "shared", property: "text", selector: null };
    const groups = groupByContent(
      [],
      [
        issue("r", "longSentences", "/a", { target }),
        issue("r", "longSentences", "/b", { target }),
      ],
    );

    expect(groups.map((group) => group.path)).toEqual(["/a", "/b"]);
  });
});

describe("inPageOrder", () => {
  const paths = new Map([
    ["page", "/home"],
    ["header", "/home/header"],
    ["teaser", "/home/main/teaser"],
    ["text", "/home/main/text"],
    ["footer", "/home/footer"],
    ["shared", "/sites/digitall/contents/shared"],
  ]);
  const on = (nodeUuid: string | null, severity = "MAJOR") =>
    issue("r", "c", "/home", {
      severity,
      target: { nodeUuid, property: null, selector: null },
    });

  it("puts the main resource first, then the nodes in the order of the page, then the nodes out of it", () => {
    const groups = groupByContent(
      [],
      [
        on("shared"),
        on("shared"),
        on("footer"),
        on("text"),
        on("text"),
        on("page", "MINOR"),
        on(null, "MINOR"),
        on("teaser"),
        on("gone", "MINOR"),
        on("header", "MINOR"),
      ],
      "page",
    );
    expect(groups.map((group) => group.nodeUuid)).toEqual([
      "shared",
      "text",
      "footer",
      "teaser",
      "page",
      "gone",
      "header",
    ]);

    const ordered = inPageOrder(
      groups,
      ["/home/header", "/home/main", "/home/main/teaser", "/home/main/text", "/home/footer"],
      (uuid) => paths.get(uuid),
    );

    expect(ordered.map((group) => group.nodeUuid)).toEqual([
      "page",
      "header",
      "teaser",
      "text",
      "footer",
      "shared",
      "gone",
    ]);
    expect(ordered[0].issues).toHaveLength(2);
  });

  it("puts the main resource first and keeps the order of the others when the page gives none", () => {
    const groups = groupByContent([], [on("text"), on("text"), on("footer"), on("page")], "page");

    expect(inPageOrder(groups, [], (uuid) => paths.get(uuid)).map((g) => g.nodeUuid)).toEqual([
      "page",
      "text",
      "footer",
    ]);
  });
});

describe("countSeverities", () => {
  it("counts a severity it does not know as minor", () => {
    expect(
      countSeverities([
        issue("r", "a", "/a"),
        issue("r", "b", "/a", { severity: "MINOR" }),
        issue("r", "c", "/a", { severity: "INFO" }),
      ]),
    ).toEqual({ major: 1, minor: 2 });
  });
});
