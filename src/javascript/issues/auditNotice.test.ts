import { describe, expect, it } from "vitest";
import { auditNotice } from "./auditNotice.ts";

const t = (key: string, options?: Record<string, string>) =>
  options ? `${key} ${JSON.stringify(options)}` : key;
const label = (uuid: string) => `Group ${uuid}`;

describe("auditNotice", () => {
  it("says nothing when every group ran and the audit stored", () => {
    expect(auditNotice({ state: "STORED", failedGroupUuids: [] }, label, t, "en")).toBeUndefined();
  });

  it("names every group that failed, on the server or in the browser, as a list of the language", () => {
    expect(
      auditNotice({ state: "STORED", failedGroupUuids: ["seo", "axe"] }, label, t, "en"),
    ).toEqual({
      variant: "warning",
      text: 'panel.failedGroups {"groups":"Group seo and Group axe"}',
    });
    expect(
      auditNotice({ state: "STORED", failedGroupUuids: ["seo", "axe"] }, label, t, "fr")?.text,
    ).toBe('panel.failedGroups {"groups":"Group seo et Group axe"}');
  });

  it("puts a refusal of the browser issues before a lost audit, and a lost audit before failed groups", () => {
    expect(
      auditNotice(
        { state: "LOST", foreignError: "Wrong token", failedGroupUuids: ["seo"] },
        label,
        t,
        "en",
      ),
    ).toEqual({ variant: "danger", text: 'panel.foreignError {"error":"Wrong token"}' });
    expect(auditNotice({ state: "LOST", failedGroupUuids: ["seo"] }, label, t, "en")).toEqual({
      variant: "warning",
      text: "panel.lost",
    });
  });
});
