import { describe, expect, it } from "vitest";
import { languageOf, toAxeId, toCheckId } from "../runForeignRules.ts";
import { setting } from "./page.ts";
import { missingProperties } from "./seoTags.ts";
import { rawKey } from "./templateLabels.ts";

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

describe("rawKey", () => {
  it("finds the key that a template shows in place of a label", () => {
    expect(rawKey(" label.readMore ")).toBe("label.readMore");
    expect(rawKey("jnt_news.read_more")).toBe("jnt_news.read_more");
    expect(rawKey("digitall:label.contact")).toBe("digitall:label.contact");
    expect(rawKey("Read ???label.more??? now")).toBe("label.more");
  });

  it("leaves text, domain names and file names alone", () => {
    expect(rawKey("Read more")).toBeNull();
    expect(rawKey("example.com")).toBeNull();
    expect(rawKey("report.pdf")).toBeNull();
    expect(rawKey("e.g.")).toBeNull();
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
  const rule = {
    uuid: "r",
    nodeType: "contentgovernance:geoPageRule",
    checks: [],
    properties: [{ key: "minWords", value: "50" }, null, { key: "maxFonts", value: "" }],
  };

  it("reads a setting that the server sent", () => {
    expect(setting(rule, "minWords")).toBe(50);
  });

  it("fails the rule on a setting that the server did not send", () => {
    expect(() => setting(rule, "maxBytes")).toThrow("no setting maxBytes");
    expect(() => setting(rule, "maxFonts")).toThrow("no setting maxFonts");
  });
});
