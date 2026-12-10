import { describe, expect, it } from "vitest";
import { groupIssues, type Issue } from "./groupIssues.ts";

const issue = (ruleUuid: string, checkId: string, path: string): Issue => ({
  ruleUuid,
  checkId,
  severity: "MAJOR",
  ruleFailed: false,
  message: `${checkId} on ${path}`,
  path,
});

describe("groupIssues", () => {
  it("groups the issues by rule in the order of the rules, then by check id", () => {
    const groups = groupIssues(
      ["axe", "regexp"],
      [
        issue("regexp", "match", "/sites/digitall/home"),
        issue("axe", "linkName", "/sites/digitall/home"),
        issue("axe", "imageAlt", "/sites/digitall/home/about"),
        issue("axe", "linkName", "/sites/digitall/home/about"),
      ],
    );

    expect(groups.map((rule) => [rule.ruleUuid, rule.count])).toEqual([
      ["axe", 3],
      ["regexp", 1],
    ]);
    expect(
      groups[0].checks.map((check) => [check.checkId, check.issues.map((i) => i.path)]),
    ).toEqual([
      ["imageAlt", ["/sites/digitall/home/about"]],
      ["linkName", ["/sites/digitall/home", "/sites/digitall/home/about"]],
    ]);
  });

  it("puts a rule that the list of rules does not name last", () => {
    const groups = groupIssues(
      ["axe"],
      [issue("other", "x", "/a"), issue("axe", "imageAlt", "/b")],
    );

    expect(groups.map((rule) => rule.ruleUuid)).toEqual(["axe", "other"]);
  });

  it("returns no group when there is no issue", () => {
    expect(groupIssues(["axe"], [])).toEqual([]);
  });
});
