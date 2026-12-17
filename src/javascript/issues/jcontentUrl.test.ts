import { registry } from "@jahia/ui-extender";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { jcontentUrl } from "./jcontentUrl.ts";

vi.mock("@jahia/ui-extender", () => ({ registry: { find: vi.fn() } }));

const sitePart = (siteKey: string, path: string) =>
  path.startsWith(`/sites/${siteKey}/`) ? path.slice(`/sites/${siteKey}`.length) : "";

const ACCORDIONS = [
  {
    key: "pages",
    isEnabled: (siteKey: string) => siteKey !== "systemsite",
    canDisplayItem: ({ folderNode }: { folderNode: { path: string } }) =>
      /^\/sites\/.*/.test(folderNode.path) &&
      !/^\/sites\/[^/]+\/files((\/.*)|$)/.test(folderNode.path) &&
      !/^\/sites\/[^/]+\/contents((\/.*)|$)/.test(folderNode.path),
    getUrlPathPart: sitePart,
  },
  {
    key: "content-folders",
    canDisplayItem: ({ folderNode }: { folderNode: { path: string } }) =>
      /^\/sites\/[^/]+\/contents((\/.*)|$)/.test(folderNode.path),
    getUrlPathPart: sitePart,
  },
  { key: "apps" },
];

describe("jcontentUrl", () => {
  beforeEach(() => {
    vi.mocked(registry.find).mockReturnValue(ACCORDIONS as never);
    vi.stubGlobal("window", { contextJsParameters: { contextPath: "/ctx" } });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("asks the registry for the accordions of jContent", () => {
    jcontentUrl("digitall", "en", "/sites/digitall/home");

    expect(registry.find).toHaveBeenCalledWith({ type: "accordionItem", target: "jcontent" });
  });

  it("opens a page in the first accordion that displays it", () => {
    expect(jcontentUrl("digitall", "en", "/sites/digitall/home/about")).toBe(
      "/ctx/jahia/jcontent/digitall/en/pages/home/about",
    );
  });

  it("opens a content folder of a site or of the system site in its accordion", () => {
    expect(
      jcontentUrl("digitall", "fr", "/sites/digitall/contents/content-governance/page-level"),
    ).toBe(
      "/ctx/jahia/jcontent/digitall/fr/content-folders/contents/content-governance/page-level",
    );
    expect(
      jcontentUrl("systemsite", "en", "/sites/systemsite/contents/content-governance/site-level"),
    ).toBe(
      "/ctx/jahia/jcontent/systemsite/en/content-folders/contents/content-governance/site-level",
    );
  });

  it("encodes each character of a name but keeps the slashes", () => {
    expect(jcontentUrl("digitall", "en", "/sites/digitall/home/a b?c")).toBe(
      "/ctx/jahia/jcontent/digitall/en/pages/home/a%20b%3Fc",
    );
  });

  it("keeps the whole path for an accordion that does not cut it", () => {
    vi.mocked(registry.find).mockReturnValue([
      { key: "custom", canDisplayItem: () => true },
    ] as never);

    expect(jcontentUrl("digitall", "en", "/sites/digitall/home")).toBe(
      "/ctx/jahia/jcontent/digitall/en/custom/sites/digitall/home",
    );
  });

  it("returns undefined when no enabled accordion displays the path", () => {
    expect(jcontentUrl("systemsite", "en", "/sites/systemsite/home")).toBeUndefined();
    vi.mocked(registry.find).mockReturnValue([]);
    expect(jcontentUrl("digitall", "en", "/sites/digitall/home")).toBeUndefined();
  });
});
