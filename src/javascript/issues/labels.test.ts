import { describe, expect, it } from "vitest";
import { checkLabel, humanize, iconUrl, NO_LABELS, groupTrail, shorten } from "./labels.ts";

describe("humanize", () => {
  it("reads an id with no label as words", () => {
    expect(humanize("tooShort")).toBe("Too short");
    expect(humanize("image-alt")).toBe("Image alt");
    expect(humanize("jcr:description")).toBe("Description");
    expect(humanize("contentgovernance:metaDescriptionLength")).toBe("Meta description length");
  });
});

describe("checkLabel", () => {
  const labels = {
    ...NO_LABELS,
    groupChecks: new Map([["group/imageAlt", "Images have a text alternative"]]),
  };

  it("takes the label that the API gives the check", () => {
    expect(checkLabel(labels, "group", "imageAlt")).toBe("Images have a text alternative");
  });

  it("falls back to the id of a check with no label, or of an unknown group", () => {
    expect(checkLabel(labels, "group", "linkName")).toBe("Link name");
    expect(checkLabel(labels, "unknown", "imageAlt")).toBe("Image alt");
  });
});

describe("iconUrl", () => {
  it("adds the extension to the path that the API gives, context path included", () => {
    expect(iconUrl("/modules/assets/icons/jnt_page")).toBe("/modules/assets/icons/jnt_page.png");
    expect(iconUrl("/dx/modules/assets/icons/jnt_page")).toBe(
      "/dx/modules/assets/icons/jnt_page.png",
    );
    expect(iconUrl("/modules/luxe/icons/luxe_card.png")).toBe("/modules/luxe/icons/luxe_card.png");
    expect(iconUrl(null)).toBeUndefined();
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

describe("groupTrail", () => {
  const level = (path: string, title: string) => ({ name: path, path, rank: 0, title });
  const groups = [
    {
      uuid: "labels",
      nodeType: "contentgovernance:wcagA",
      scope: "MAIN_RESOURCE",
      title: "Labels of fields",
      domain: {
        path: "accessibility/forms",
        levels: [level("accessibility", "Accessibility"), level("accessibility/forms", "Forms")],
      },
      checks: [],
    },
  ];
  const labels = { ...NO_LABELS, groups: new Map([["labels", { label: "Labels of fields" }]]) };

  it("reads the folders of the domain, then the title of the group", () => {
    expect(groupTrail(labels, groups, "labels")).toEqual({
      domains: ["Accessibility", "Forms"],
      group: "Labels of fields",
    });
  });

  it("reads the title alone for a group with no domain", () => {
    expect(
      groupTrail({ ...labels, groups: new Map([["x", { label: "X" }]]) }, groups, "x"),
    ).toEqual({
      domains: [],
      group: "X",
    });
  });
});
