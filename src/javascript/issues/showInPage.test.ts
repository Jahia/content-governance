import { describe, expect, it } from "vitest";
import type { Issue } from "./model.ts";
import { issueLocators, lineLocators } from "./showInPage.ts";

const issue = (target: Partial<Issue["target"]>): Issue => ({
  groupUuid: "group",
  checkId: "check",
  severity: "MAJOR",
  groupFailed: false,
  message: "Message",
  path: "/sites/digitall/home",
  target: { nodeUuid: null, property: null, language: null, selector: null, ...target },
});

describe("issueLocators", () => {
  it("points an issue of an element to its selectors, then to the marker of a content", () => {
    expect(
      issueLocators(
        issue({ selector: "a.more", editFrameSelector: "html > body > a" }),
        "/sites/digitall/home/area/highlight",
      ),
    ).toEqual({
      editFrameSelector: "html > body > a",
      selector: "a.more",
      nodePath: "/sites/digitall/home/area/highlight",
    });
  });

  it("does not look for the marker of the main resource, which is the whole page", () => {
    expect(issueLocators(issue({ selector: "a.more" }), "/sites/digitall/home")).toEqual({
      editFrameSelector: undefined,
      selector: "a.more",
      nodePath: null,
    });
  });

  it("offers nothing for an issue on something missing or on a property", () => {
    expect(issueLocators(issue({}), "/sites/digitall/home")).toBeNull();
    expect(issueLocators(issue({}), "/sites/digitall/home/area/news")).toBeNull();
    expect(issueLocators(issue({ property: "jcr:title" }), "/sites/digitall/home")).toBeNull();
  });
});

describe("lineLocators, in By check", () => {
  const content = "/sites/digitall/home/area/highlight";

  it("shows the node of an issue with no element, such as a forbidden term in a text", () => {
    expect(lineLocators(issue({ property: "text" }), content)).toEqual({ nodePath: content });
    expect(lineLocators(issue({}), content)).toEqual({ nodePath: content });
  });

  it("shows the element of an issue of an element, then its node", () => {
    expect(lineLocators(issue({ selector: "a.more" }), content)).toEqual({
      editFrameSelector: undefined,
      selector: "a.more",
      nodePath: content,
    });
  });

  it("offers nothing for an issue of the main resource with no element", () => {
    expect(lineLocators(issue({ property: "jcr:title" }), "/sites/digitall/home")).toBeNull();
    expect(lineLocators(issue({}), null)).toBeNull();
  });
});

describe("the hover of an issue of By content", () => {
  const content = "/sites/digitall/home/area-main/highlight";

  it("shows what its Show shows, else the node of its group, and nothing for the page", () => {
    const element = issue({ selector: "a.more" });
    expect(lineLocators(element, content)).toEqual(issueLocators(element, content));
    const term = issue({ property: "text" });
    expect(issueLocators(term, content)).toBeNull();
    expect(lineLocators(term, content)).toEqual({ nodePath: content });
    expect(lineLocators(term, "/sites/digitall/home")).toBeNull();
  });
});
