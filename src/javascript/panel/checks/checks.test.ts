import { describe, expect, it } from "vitest";
import { languageOf, toAxeId, toCheckId } from "../runForeignGroups.ts";
import { setting } from "./page.ts";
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

describe("setting", () => {
  const group = {
    uuid: "r",
    nodeType: "contentgovernance:geoPage",
    checks: [],
    properties: [{ key: "minWords", value: "50" }, null, { key: "maxFonts", value: "" }],
  };

  it("reads a setting that the server sent", () => {
    expect(setting(group, "minWords")).toBe(50);
  });

  it("fails the group on a setting that the server did not send", () => {
    expect(() => setting(group, "maxBytes")).toThrow("no setting maxBytes");
    expect(() => setting(group, "maxFonts")).toThrow("no setting maxFonts");
  });
});
