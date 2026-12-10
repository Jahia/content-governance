import { describe, expect, it } from "vitest";
import { checkLabel, humanize, NO_LABELS, ruleTrail, shorten } from "./labels.ts";

describe("humanize", () => {
  it("reads an id with no label as words", () => {
    expect(humanize("tooShort")).toBe("Too short");
    expect(humanize("image-alt")).toBe("Image alt");
    expect(humanize("jcr:description")).toBe("Description");
    expect(humanize("contentgovernance:metaDescriptionLengthRule")).toBe(
      "Meta description length rule",
    );
  });
});

describe("checkLabel", () => {
  const labels = {
    ...NO_LABELS,
    ruleTypeOf: new Map([["rule", "contentgovernance:axeRule"]]),
    ruleChecks: new Map(),
    checks: new Map([["contentgovernance:axeRule/imageAlt", "Images have a text alternative"]]),
  };

  it("takes the label of the property of the rule type", () => {
    expect(checkLabel(labels, "rule", "imageAlt")).toBe("Images have a text alternative");
  });

  it("falls back to the id of a check with no label yet, or of an unknown rule", () => {
    expect(checkLabel(labels, "rule", "linkName")).toBe("Link name");
    expect(checkLabel(labels, "unknown", "imageAlt")).toBe("Image alt");
  });
});

describe("shorten", () => {
  it("keeps a short name", () => {
    expect(shorten("About")).toBe("About");
  });
  it("cuts a long text at a word", () => {
    expect(shorten("Digitall is a global network of leading companies", 20)).toBe(
      "Digitall is a global…",
    );
  });
});

describe("ruleTrail", () => {
  const level = (path: string, title: string) => ({ name: path, path, rank: 0, title });
  const rules = [
    {
      uuid: "labels",
      nodeType: "contentgovernance:axeRule",
      scope: "MAIN_RESOURCE",
      domain: {
        path: "accessibility/forms",
        levels: [level("accessibility", "Accessibility"), level("accessibility/forms", "Forms")],
      },
      checks: [],
    },
  ];
  const labels = { ...NO_LABELS, rules: new Map([["labels", { label: "Labels of fields" }]]) };

  it("reads the folders of the domain, then the title of the rule", () => {
    expect(ruleTrail(labels, rules, "labels")).toBe("Accessibility › Forms › Labels of fields");
  });

  it("reads the title alone for a rule with no domain", () => {
    expect(ruleTrail({ ...labels, rules: new Map([["x", { label: "X" }]]) }, rules, "x")).toBe("X");
  });
});
