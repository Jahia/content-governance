import axe from "axe-core";
import { describe, expect, it } from "vitest";
import axeInspector from "../../main/java/org/jahia/community/contentgovernance/inspectors/AxeInspector.java?raw";
import { axeIdsByCheckId, type ForeignCheckGroup, runForeignGroups } from "./runForeignGroups.ts";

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
