import { describe, expect, it } from "vitest";
import { languageOf } from "../runForeignGroups.ts";
import { threshold } from "./page.ts";

describe("languageOf", () => {
  it("reads the content language of a render URL", () => {
    expect(languageOf("/jahia/cms/render/default/fr/sites/digitall/home.html")).toBe("fr");
    expect(languageOf("/somewhere")).toBe("");
  });
});

describe("threshold", () => {
  const group = {
    uuid: "g",
    nodeType: "contentgovernance:ecodesign",
    checks: [{ id: "pageWeight", threshold: 1500 }, null, { id: "autoplay", threshold: null }],
    properties: [],
  };

  it("reads the threshold that the server sent for a graded check", () => {
    expect(threshold(group, "pageWeight")).toBe(1500);
  });

  it("fails the group on a check that has no threshold", () => {
    expect(() => threshold(group, "autoplay")).toThrow("no threshold for autoplay");
    expect(() => threshold(group, "requests")).toThrow("no threshold for requests");
  });
});
