import axe from "axe-core";
import { describe, expect, it } from "vitest";
import axeInspector from "../../main/java/org/jahia/community/contentgovernance/inspectors/AxeInspector.java?raw";
import {
  axeIdsByCheckId,
  firstIssues,
  type ForeignCheckGroup,
  runForeignGroups,
} from "./runForeignGroups.ts";

const group: ForeignCheckGroup = {
  uuid: "eco",
  nodeType: "contentgovernance:ecodesign",
  checks: [{ id: "autoplay" }],
  properties: [],
};

describe("runForeignGroups", () => {
  it("fails every group when the page lands on another origin, instead of waiting for good", async () => {
    const outcome = await runForeignGroups("data:text/html,<p>Login</p>", [group], "home", "en");

    expect(outcome).toEqual({ issues: [], ranGroupUuids: [], failedGroupUuids: ["eco"] });
    expect(document.querySelector("iframe")).toBeNull();
  });

  it("counts more resources than the default buffer of Resource Timing", async () => {
    const images = Array.from(
      { length: 300 },
      (_, i) => `<img src="${location.origin}/missing.png?${i}">`,
    ).join("");
    const url = URL.createObjectURL(new Blob([images], { type: "text/html" }));
    const requests: ForeignCheckGroup = {
      ...group,
      checks: [{ id: "requests", threshold: 0 }],
    };

    const outcome = await runForeignGroups(url, [requests], "home", "en");

    expect(outcome.issues.map(({ data }) => data)).toEqual([[{ key: "value", value: "301" }]]);
  });

  it("fails every group and removes its frame once the audit is aborted", async () => {
    const controller = new AbortController();
    controller.abort();

    const outcome = await runForeignGroups(
      "about:blank",
      [group],
      "home",
      "en",
      undefined,
      controller.signal,
    );

    expect(outcome.failedGroupUuids).toEqual(["eco"]);
    expect(document.querySelector("iframe")).toBeNull();
  });
});

describe("axeIdsByCheckId", () => {
  it("maps every axe check of the server to a rule of the bundled axe-core", () => {
    const list = /CHECKS = List\.of\(([^)]*)\)/.exec(axeInspector)?.[1] ?? "";
    const checkIds = [...list.matchAll(/"(\w+)"/g)].map(([, id]) => id);
    const axeIds = axeIdsByCheckId(axe.getRules().map(({ ruleId }) => ruleId));

    expect(checkIds.length).toBeGreaterThan(40);
    expect(checkIds.filter((checkId) => !axeIds.has(checkId.toLowerCase()))).toEqual([]);
  });
});

describe("firstIssues", () => {
  it("keeps the first 100 issues of each check, in their order", () => {
    const issues = Array.from({ length: 150 }, (_, n) => [
      { checkId: "a", n },
      { checkId: "b", n },
    ]).flat();

    expect(firstIssues(issues)).toEqual(issues.slice(0, 200));
  });
});
