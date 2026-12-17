import { describe, expect, it } from "vitest";
import {
  checkLabel,
  humanize,
  iconUrl,
  type LabelledTarget,
  NO_LABELS,
  groupTrail,
  shorten,
  toLabels,
} from "./labels.ts";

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
    groupChecks: new Map([["group/image-alt", "Images have a text alternative"]]),
  };

  it("takes the label that the API gives the check", () => {
    expect(checkLabel(labels, "group", "image-alt")).toBe("Images have a text alternative");
  });

  it("falls back to the id of a check with no label, or of an unknown group", () => {
    expect(checkLabel(labels, "group", "link-name")).toBe("Link name");
    expect(checkLabel(labels, "unknown", "image-alt")).toBe("Image alt");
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
  const groups = [
    {
      uuid: "labels",
      nodeType: "contentgovernance:wcagA",
      title: "Labels of fields",
      domain: { name: "accessibility", rank: 0, title: "Accessibility" },
      checks: [],
    },
  ];
  const labels = { ...NO_LABELS, groups: new Map([["labels", { label: "Labels of fields" }]]) };

  it("reads the title of the domain, then the title of the group", () => {
    expect(groupTrail(labels, groups, "labels")).toEqual({
      domain: "Accessibility",
      group: "Labels of fields",
    });
  });

  it("reads the title alone for a group it does not know", () => {
    expect(
      groupTrail({ ...labels, groups: new Map([["x", { label: "X" }]]) }, groups, "x"),
    ).toEqual({
      domain: undefined,
      group: "X",
    });
  });
});

describe("toLabels", () => {
  const node = (uuid: string) =>
    ({
      uuid,
      workspace: "EDIT",
      path: `/sites/digitall/home/${uuid}`,
      displayName: `Name of ${uuid}`,
      primaryNodeType: { name: "jnt:text", displayName: "Text", icon: "/icons/text" },
    }) as unknown as LabelledTarget["node"];

  it("labels each node that the API returned, and skips a target whose node is gone", () => {
    const labels = toLabels(
      [],
      [
        { node: node("a"), property: "text", propertyLabel: "Body" },
        { node: null, property: "jcr:title", propertyLabel: null },
        { node: node("a"), property: "jcr:title", propertyLabel: "jcr:title" },
        { node: node("c") },
      ],
      "en",
    );

    expect([...labels.nodes.keys()]).toEqual(["a", "c"]);
    expect(labels.nodes.get("a")).toMatchObject({
      name: "Name of a",
      type: "Text",
      icon: "/icons/text.png",
    });
    expect(labels.nodes.get("a")?.properties.get("text")).toBe("Body");
  });
});
