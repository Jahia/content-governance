import { describe, expect, it } from "vitest";
import { languageOf, toAxeId, toCheckId } from "../runForeignGroups.ts";
import { threshold } from "./page.ts";
import { missingProperties } from "./seoTags.ts";

describe("the ids of the axe checks", () => {
  it("turn back into the ids of axe-core", () => {
    for (const id of [
      "image-alt",
      "html-xml-lang-mismatch",
      "landmark-no-duplicate-contentinfo",
      "p-as-heading",
    ]) {
      expect(toAxeId(toCheckId(id))).toBe(id);
    }
    expect(toCheckId("image-alt")).toBe("imageAlt");
    expect(toCheckId("label")).toBe("fieldLabel");
    expect(toAxeId("fieldLabel")).toBe("label");
  });
});

describe("languageOf", () => {
  it("reads the content language of a render URL", () => {
    expect(languageOf("/jahia/cms/render/default/fr/sites/digitall/home.html")).toBe("fr");
    expect(languageOf("/somewhere")).toBe("");
  });
});

describe("missingProperties", () => {
  it("lists the required properties that a JSON-LD node lacks", () => {
    expect(
      missingProperties({ "@type": "Event", "name": "Launch", "startDate": "2026-12-10" }),
    ).toEqual([{ type: "Event", properties: "location" }]);
    expect(
      missingProperties({ "@graph": [{ "@type": "schema:Product", "name": "A", "offers": {} }] }),
    ).toEqual([]);
    expect(missingProperties([{ "@type": ["Article", "Recipe"], "name": "Soup" }])).toEqual([
      { type: "Recipe", properties: "image" },
    ]);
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
