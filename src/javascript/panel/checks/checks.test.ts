import { describe, expect, it } from "vitest";
import { axeIdsByCheckId, languageOf } from "../runForeignGroups.ts";
import { threshold } from "./page.ts";

describe("the ids of the axe checks", () => {
  it("find the ids of axe-core", () => {
    const axeIds = axeIdsByCheckId([
      "image-alt",
      "html-xml-lang-mismatch",
      "label",
      "p-as-heading",
    ]);
    expect(axeIds.get("imagealt")).toBe("image-alt");
    expect(axeIds.get("htmlxmllangmismatch")).toBe("html-xml-lang-mismatch");
    expect(axeIds.get("fieldlabel")).toBe("label");
    expect(axeIds.get("label")).toBeUndefined();
  });
});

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
