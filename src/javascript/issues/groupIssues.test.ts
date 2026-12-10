import { describe, expect, it } from "vitest";
import { countSeverities, groupByContent, groupByRule } from "./groupIssues.ts";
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
      ["axe", "regexp"],
      [
        issue("regexp", "match", "/sites/digitall/home"),
        issue("axe", "linkName", "/sites/digitall/home"),
        issue("axe", "imageAlt", "/sites/digitall/home/about"),
        issue("axe", "linkName", "/sites/digitall/home/about"),
      ],
    );

    expect(groups.map((rule) => [rule.ruleUuid, rule.major])).toEqual([
      ["axe", 3],
      ["regexp", 1],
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
      ["axe", "regexp"],
      [
        issue("axe", "colorContrast", "/a", { severity: "MINOR" }),
        issue("axe", "colorContrast", "/b", { severity: "MINOR" }),
        issue("regexp", "match", "/a"),
        issue("axe", "imageAlt", "/a"),
      ],
    );

    expect(groups.map((rule) => rule.ruleUuid)).toEqual(["axe", "regexp"]);
    expect(groups[0].checks.map((check) => check.checkId)).toEqual(["imageAlt", "colorContrast"]);

    const minorOnly = groupByRule(
      ["axe", "regexp"],
      [issue("axe", "colorContrast", "/a", { severity: "MINOR" }), issue("regexp", "match", "/a")],
    );
    expect(minorOnly.map((rule) => rule.ruleUuid)).toEqual(["regexp", "axe"]);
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
      ["regexp", "length", "axe"],
      [
        issue("length", "tooLong", "/home", { target: description, severity: "MINOR" }),
        issue("axe", "imageAlt", "/home", {
          target: { nodeUuid: "teaser", property: null, selector: "img" },
        }),
        issue("regexp", "match", "/home", {
          target: { nodeUuid: "page", property: "jcr:title", selector: null },
        }),
      ],
    );

    expect(groups.map((group) => [group.nodeUuid, group.major, group.minor])).toEqual([
      ["page", 1, 1],
      ["teaser", 1, 0],
    ]);
    expect(groups[0].issues.map((i) => i.checkId)).toEqual(["match", "tooLong"]);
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
      [issue("r", "match", "/a", { target }), issue("r", "match", "/b", { target })],
    );

    expect(groups.map((group) => group.path)).toEqual(["/a", "/b"]);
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
