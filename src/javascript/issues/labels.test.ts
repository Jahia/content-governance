import { describe, expect, it } from "vitest";
import { checkLabel, humanize, NO_LABELS, shorten } from "./labels.ts";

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
