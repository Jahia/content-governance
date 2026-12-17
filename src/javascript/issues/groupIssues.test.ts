import { describe, expect, it } from "vitest";
import {
  countSeverities,
  groupByContent,
  groupByCheckGroup,
  inPageOrder,
  sharedLanguage,
} from "./groupIssues.ts";
import type { Issue, Severity } from "./model.ts";

const issue = (
  groupUuid: string,
  checkId: string,
  path: string,
  overrides: Partial<Issue> = {},
): Issue => ({
  groupUuid,
  checkId,
  severity: "MAJOR",
  groupFailed: false,
  message: `${checkId} on ${path}`,
  path,
  target: { nodeUuid: null, property: null, language: null, selector: null },
  ...overrides,
});

describe("groupByCheckGroup", () => {
  it("groups the issues by group of checks in the order of the groups, then by check", () => {
    const groups = groupByCheckGroup(
      ["axe", "readability"],
      [
        issue("readability", "longSentences", "/sites/digitall/home"),
        issue("axe", "link-name", "/sites/digitall/home"),
        issue("axe", "image-alt", "/sites/digitall/home/about"),
        issue("axe", "link-name", "/sites/digitall/home/about"),
      ],
    );

    expect(groups.map((checkGroup) => [checkGroup.groupUuid, checkGroup.major])).toEqual([
      ["axe", 3],
      ["readability", 1],
    ]);
    expect(
      groups[0].checks.map((check) => [check.checkId, check.issues.map((i) => i.path)]),
    ).toEqual([
      ["link-name", ["/sites/digitall/home", "/sites/digitall/home/about"]],
      ["image-alt", ["/sites/digitall/home/about"]],
    ]);
  });

  it("puts the groups of checks and the checks with a major issue first", () => {
    const groups = groupByCheckGroup(
      ["axe", "readability"],
      [
        issue("axe", "color-contrast", "/a", { severity: "MINOR" }),
        issue("axe", "color-contrast", "/b", { severity: "MINOR" }),
        issue("readability", "longSentences", "/a"),
        issue("axe", "image-alt", "/a"),
      ],
    );

    expect(groups.map((checkGroup) => checkGroup.groupUuid)).toEqual(["axe", "readability"]);
    expect(groups[0].checks.map((check) => check.checkId)).toEqual(["image-alt", "color-contrast"]);

    const minorOnly = groupByCheckGroup(
      ["axe", "readability"],
      [
        issue("axe", "color-contrast", "/a", { severity: "MINOR" }),
        issue("readability", "longSentences", "/a"),
      ],
    );
    expect(minorOnly.map((checkGroup) => checkGroup.groupUuid)).toEqual(["readability", "axe"]);
  });

  it("gives a check the severity of its worst issue, and lists its major issues first", () => {
    const groups = groupByCheckGroup(
      ["ecodesign"],
      [
        issue("ecodesign", "heavyAssets", "/a", { severity: "MINOR", message: "app.js" }),
        issue("ecodesign", "heavyAssets", "/a", { message: "vendor.js" }),
        issue("ecodesign", "heavyAssets", "/a", { severity: "MINOR", message: "theme.css" }),
      ],
    );

    expect(groups[0].checks[0].severity).toBe("MAJOR");
    expect(groups[0].checks[0].issues.map((i) => i.message)).toEqual([
      "vendor.js",
      "app.js",
      "theme.css",
    ]);
  });

  it("puts a group of checks that the list of groups does not name last", () => {
    const groups = groupByCheckGroup(
      ["axe"],
      [issue("other", "x", "/a"), issue("axe", "image-alt", "/b")],
    );

    expect(groups.map((checkGroup) => checkGroup.groupUuid)).toEqual(["axe", "other"]);
  });

  it("returns no group when there is no issue", () => {
    expect(groupByCheckGroup(["axe"], [])).toEqual([]);
  });
});

describe("groupByContent", () => {
  it("puts the issues of every group of checks and every property of one content together, major first", () => {
    const description = {
      nodeUuid: "page",
      property: "jcr:description",
      language: null,
      selector: null,
    };
    const groups = groupByContent(
      ["readability", "length", "axe"],
      [
        issue("length", "tooLong", "/home", { target: description, severity: "MINOR" }),
        issue("axe", "image-alt", "/home", {
          target: { nodeUuid: "teaser", property: null, language: null, selector: "img" },
        }),
        issue("readability", "longSentences", "/home", {
          target: { nodeUuid: "page", property: "jcr:title", language: null, selector: null },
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
        issue("axe", "image-alt", "/home", {
          target: { nodeUuid: null, property: null, language: null, selector: "img" },
        }),
        issue("length", "tooShort", "/home", {
          target: { nodeUuid: "page", property: "jcr:title", language: null, selector: null },
        }),
      ],
      "page",
    );

    expect(groups.map((group) => [group.nodeUuid, group.issues.length])).toEqual([["page", 2]]);
  });

  it("keeps apart the same content seen from two main resources", () => {
    const target = { nodeUuid: "shared", property: "text", language: null, selector: null };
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
  const on = (nodeUuid: string | null, severity: Severity = "MAJOR") =>
    issue("r", "c", "/home", {
      severity,
      target: { nodeUuid, property: null, language: null, selector: null },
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
      "page",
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

    expect(
      inPageOrder(groups, [], "page", (uuid) => paths.get(uuid)).map((g) => g.nodeUuid),
    ).toEqual(["page", "text", "footer"]);
  });

  it("keeps the main resource first when no node has a label", () => {
    const groups = groupByContent([], [on("text"), on("text"), on("page", "MINOR")], "page");

    expect(
      inPageOrder(groups, ["/home/main/text"], "page", () => undefined).map((g) => g.nodeUuid),
    ).toEqual(["page", "text"]);
  });
});

describe("countSeverities", () => {
  it("counts a severity it does not know as minor", () => {
    expect(
      countSeverities([
        issue("r", "a", "/a"),
        issue("r", "b", "/a", { severity: "MINOR" }),
        issue("r", "c", "/a", { severity: "INFO" as Severity }),
      ]),
    ).toEqual({ major: 1, minor: 2 });
  });
});

describe("sharedLanguage", () => {
  const inLanguage = (language: string | null) =>
    issue("t", "missingTranslations", "/a", {
      target: { nodeUuid: "n", property: null, language, selector: null },
    });

  it("opens the language that every issue of the content points to", () => {
    expect(sharedLanguage([inLanguage("de"), inLanguage("de")])).toBe("de");
  });

  it("keeps the current language when the issues disagree or point to none", () => {
    expect(sharedLanguage([inLanguage("de"), inLanguage(null)])).toBeNull();
    expect(sharedLanguage([inLanguage("de"), inLanguage("fr")])).toBeNull();
    expect(sharedLanguage([])).toBeNull();
  });
});
