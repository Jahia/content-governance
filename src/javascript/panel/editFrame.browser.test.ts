import { afterEach, describe, expect, it, vi } from "vitest";
import type { ForeignIssue } from "./checks/page.ts";
import {
  fetchPageOrder,
  findNodes,
  markerPaths,
  matchElement,
  pageOrder,
  parseEditFrame,
  place,
} from "./editFrame.ts";
import { find } from "./highlight.ts";

const ABOUT = "/sites/digitall/home/about";

// Modelled on the edit frame of Digitall About and of the Luxe home, Jahia 8.2.2 and jContent 3.8.2.
const EDIT_FRAME = `<!DOCTYPE html>
<html lang="en"><head><title>About</title><style>.banner { color: red }</style></head>
<body class="header-fixed" jahia-parse-html="true">
<div jahiatype="mainmodule" path="${ABOUT}" locale="en" templateName="default">
<div class="wrapper">
  <div class="header-v8">
    <nav><a href="/cms/editframe/default/en/sites/digitall/home.html"><img src="/logo.png"></a></nav>
    <div class="jahia-template-gxt" jahiatype="module" id="module1a" type="existingNode" path="/virtualArea/menu">
      <ul class="menu"><li><a href="/cms/editframe/default/en/sites/digitall/home.html">Home</a></li></ul>
    </div>
  </div>
  <div class="jahia-template-gxt" jahiatype="module" id="module2b" type="area" path="${ABOUT}/landing">
    <div class="jahia-template-gxt" jahiatype="module" id="module3c" type="existingNode" path="${ABOUT}/landing/banner">
      <section class="banner"><h1>About us</h1><img src="/banner.jpg"></section>
    </div>
    <div class="jahia-template-gxt" jahiatype="module" id="module4d" type="placeholder" path="*"></div>
  </div>
  <div class="container">
    <div class="jahia-template-gxt" jahiatype="module" id="module5e" type="area" path="${ABOUT}/area-main">
      <div class="jahia-template-gxt" jahiatype="module" id="module6f" type="existingNode" path="${ABOUT}/area-main/news">
        <ul class="news"><li class="editor">Drop news here</li><li>Launch</li><li>Release</li></ul>
      </div>
      <div class="jahia-template-gxt" jahiatype="module" id="module7a" type="existingNode" path="${ABOUT}/area-main/video">
        <div class="video" data-src="/intro.mp4"><script>var player = 1;</script></div>
      </div>
      <div class="jahia-template-gxt" jahiatype="module" id="module8b" type="placeholder" path="*">
        <p class="hint">Any content</p>
      </div>
    </div>
  </div>
  <div class="jahia-template-gxt" jahiatype="module" id="module9c" type="absoluteArea" path="/sites/digitall/home/footer">
    <footer><p>© Digitall</p></footer>
  </div>
</div>
</div>
</body></html>`;

const PREVIEW = `<!DOCTYPE html>
<html lang="en"><head><title>About</title><style>.banner { color: blue }</style></head>
<body class="header-fixed">
<div class="wrapper">
  <div class="header-v8">
    <nav><a href="/cms/render/default/en/sites/digitall/home.html"><img src="/logo.png"></a></nav>
    <ul class="menu"><li><a href="/cms/render/default/en/sites/digitall/home.html">Home</a></li></ul>
  </div>
  <section class="banner"><h1>About us</h1><img src="/banner.jpg"></section>
  <div class="container">
    <ul class="news"><li>Launch</li><li>Release</li></ul>
    <div class="video" data-src="/intro.mp4"><script>var player = 2;</script></div>
    <p class="hint">Any content</p>
  </div>
  <footer><p>© Digitall</p></footer>
</div>
</body></html>`;

function preview(): Document {
  const doc = Document.parseHTMLUnsafe(PREVIEW);
  const button = doc.createElement("button");
  button.textContent = "Play";
  doc.querySelector(".video")?.append(button);
  const cookies = doc.createElement("aside");
  cookies.innerHTML = "<button>Accept</button>";
  doc.body.append(cookies);
  return doc;
}

const at = (doc: Document, selector: string) => {
  const element = doc.querySelector(selector);
  if (!element) {
    throw new Error(`No ${selector} in the fixture`);
  }
  return element;
};

const markerOf = (element: Element | null | undefined) =>
  element?.closest("[jahiatype]")?.getAttribute("path");

describe("parseEditFrame", () => {
  it("removes the markers from the copy and keeps the marked original of each element", () => {
    const { copy, originals } = parseEditFrame(EDIT_FRAME);
    expect(copy.querySelector("[jahiatype]")).toBeNull();
    expect(copy.querySelector(".wrapper")?.parentElement).toBe(copy.body);
    expect(copy.querySelector(".container > ul.news")).not.toBeNull();
    expect(markerOf(originals.get(at(copy, ".banner > h1")))).toBe(`${ABOUT}/landing/banner`);
    expect(markerOf(originals.get(at(copy, "footer > p")))).toBe("/sites/digitall/home/footer");
  });

  it("drops the ids of the markers, which change at each render", () => {
    const { copy, originals } = parseEditFrame(EDIT_FRAME);
    const marked = originals.get(copy.body)?.ownerDocument;
    expect(marked?.querySelectorAll("[jahiatype]").length).toBe(10);
    expect(marked?.querySelector("[jahiatype][id]")).toBeNull();
  });

  it("runs no script", () => {
    const { copy } = parseEditFrame(
      "<body><script>document.body.setAttribute('ran', '')</script><p>Text</p></body>",
    );
    expect(copy.body.hasAttribute("ran")).toBe(false);
  });
});

describe("matchElement", () => {
  const { copy } = parseEditFrame(EDIT_FRAME);
  const doc = preview();

  it("takes the element of the selector when its tag and its text agree", () => {
    expect(matchElement(copy, at(doc, ".banner > h1"), ".banner > h1")?.textContent).toBe(
      "About us",
    );
    expect(matchElement(copy, at(doc, ".banner > img"), "section > img")?.getAttribute("src")).toBe(
      "/banner.jpg",
    );
  });

  it("ignores the links, which point to the preview or to the edit frame", () => {
    expect(matchElement(copy, at(doc, "nav > a"), ".header-v8 > nav > a")?.tagName).toBe("A");
  });

  it("ignores the text of scripts and styles", () => {
    const video = at(Document.parseHTMLUnsafe(PREVIEW), ".video");
    expect(matchElement(copy, video, ".video")?.className).toBe("video");
  });

  it("refuses a selector that finds another text, and takes the twin in the parent", () => {
    const match = matchElement(copy, at(doc, ".news > li:nth-child(1)"), ".news > li:nth-child(1)");
    expect(match?.textContent).toBe("Launch");
  });

  it("takes the twin in the nearest parent that holds one, past a parent that holds none", () => {
    const company = (name: string) =>
      `<div jahiatype="module" type="existingNode" path="/sites/digitall/companies/${name}">
        <div class="item"><a href="/cms/editframe/default/en/${name}.html"><img src="/${name}.png"></a></div>
      </div>`;
    const frame = parseEditFrame(
      `<body><div class="carousel">${company("foods")}${company("med")}</div></body>`,
    );
    const slide = (name: string) =>
      `<div class="slide"><div class="item"><a href="/cms/render/default/en/${name}.html"><img src="/${name}.png"></a></div></div>`;
    // The script of the carousel moves the slides into wrappers, and adds its controls.
    const carousel = Document.parseHTMLUnsafe(
      `<body><div class="carousel"><div class="outer"><div class="wrapper">${slide("foods")}${slide("med")}</div></div><div class="controls"></div></div></body>`,
    );
    const med = ".slide:nth-child(2) > .item > a";
    expect(place(frame, at(carousel, med), med)?.paths).toEqual(["/sites/digitall/companies/med"]);
    expect(place(frame, at(carousel, `${med} > img`), `${med} > img`)?.paths).toEqual([
      "/sites/digitall/companies/med",
    ]);
  });

  it("finds an element that a script built through its parent", () => {
    expect(matchElement(copy, at(doc, ".video > button"), ".video > button")?.className).toBe(
      "video",
    );
  });

  it("gives the main resource for the page and when the parents reach the body", () => {
    expect(matchElement(copy, doc.documentElement, "html")).toBeNull();
    expect(matchElement(copy, doc.body, "body")).toBeNull();
    expect(matchElement(copy, at(doc, "aside > button"), "aside > button")).toBeNull();
  });

  it("refuses a selector that finds several elements", () => {
    const match = matchElement(copy, at(doc, ".news > li:nth-child(2)"), "li");
    expect(match?.textContent).toBe("Release");
  });
});

describe("markerPaths", () => {
  const { copy, originals } = parseEditFrame(EDIT_FRAME);
  const pathsOf = (selector: string) => markerPaths(originals.get(at(copy, selector)) as Element);

  it("lists the markers out to the main resource, innermost first", () => {
    expect(pathsOf(".banner > h1")).toEqual([`${ABOUT}/landing/banner`, `${ABOUT}/landing`]);
    expect(pathsOf("footer")).toEqual(["/sites/digitall/home/footer"]);
  });

  it("skips the placeholders", () => {
    expect(pathsOf(".hint")).toEqual([`${ABOUT}/area-main`]);
  });

  it("keeps a path that may name no node, such as the menu of Luxe", () => {
    expect(pathsOf(".menu a")).toEqual(["/virtualArea/menu"]);
  });

  it("gives nothing for what the template renders around the contents", () => {
    expect(pathsOf("nav > a")).toEqual([]);
  });
});

describe("place", () => {
  it("locates the element in the marked edit frame, without the ids of the markers", () => {
    const frame = parseEditFrame(EDIT_FRAME);
    const found = place(frame, at(preview(), ".banner > h1"), ".banner > h1");
    const marked = frame.originals.get(frame.copy.body)?.ownerDocument;
    expect(found?.editFrameSelector).not.toContain("#module");
    expect(marked?.querySelector(found?.editFrameSelector ?? "")?.textContent).toBe("About us");
  });
});

describe("pageOrder", () => {
  afterEach(() => vi.restoreAllMocks());

  const MARKED = `<body><div jahiatype="mainmodule" path="/home">
    <div jahiatype="module" type="existingNode" path="/home/header"><h1>Header</h1></div>
    <div jahiatype="module" type="area" path="/home/main">
      <div jahiatype="module" type="existingNode" path="/home/main/list">
        <div jahiatype="module" type="existingNode" path="/home/main/list/b"><p>B</p></div>
        <div jahiatype="module" type="existingNode" path="/home/main/list/a"><p>A</p></div>
      </div>
      <div jahiatype="module" type="placeholder" path="*"></div>
      <div jahiatype="module" type="existingNode" path="/home/header"><p>Header again</p></div>
    </div>
    <div jahiatype="module" type="absoluteArea" path="/home/footer"><footer></footer></div>
  </div></body>`;

  it("lists the paths of the markers in document order, each once, a list before its children", () => {
    expect(pageOrder(Document.parseHTMLUnsafe(MARKED))).toEqual([
      "/home/header",
      "/home/main",
      "/home/main/list",
      "/home/main/list/b",
      "/home/main/list/a",
      "/home/footer",
    ]);
  });

  it("reads the edit frame of the main resource in its language", async () => {
    const fetch = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response(MARKED));
    expect(await fetchPageOrder("/home", "fr")).toHaveLength(6);
    expect(fetch.mock.calls[0][0]).toBe("/cms/editframe/default/fr/home.html?redirect=false");
  });
});

describe("findNodes", () => {
  afterEach(() => vi.restoreAllMocks());

  const UUIDS = new Map([
    [`${ABOUT}/landing/banner`, "banner-uuid"],
    [`${ABOUT}/area-main/news`, "news-uuid"],
    ["/sites/digitall/home/footer", "footer-uuid"],
  ]);

  const issueOf = (element: Element | undefined, selector?: string): ForeignIssue => ({
    groupUuid: "group",
    checkId: "image-alt",
    nodeUuid: "about-uuid",
    ...(selector ? { locator: [{ key: "selector", value: selector }] } : {}),
    data: [],
    element,
  });

  it("points each issue to the nearest marker that names a node, and adds its locator", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response(EDIT_FRAME));
    const asked: string[][] = [];
    const doc = preview();
    const issues = await findNodes(
      [
        issueOf(at(doc, ".banner > img"), ".banner > img"),
        issueOf(at(doc, ".news > li:nth-child(2)"), ".news > li:nth-child(2)"),
        issueOf(at(doc, ".menu a"), ".menu a"),
        issueOf(at(doc, "nav > a > img"), "nav > a > img"),
        issueOf(at(doc, "aside > button"), "aside > button"),
        issueOf(undefined),
      ],
      "/cms/editframe/default/en/sites/digitall/home/about.html?redirect=false",
      async (paths) => {
        asked.push([...paths]);
        return UUIDS;
      },
    );
    expect(issues.map((issue) => issue.nodeUuid)).toEqual([
      "banner-uuid",
      "news-uuid",
      "about-uuid",
      "about-uuid",
      "about-uuid",
      "about-uuid",
    ]);
    expect(asked).toHaveLength(1);
    expect(asked[0]).toContain("/virtualArea/menu");
    const keys = issues.map((issue) => issue.locator?.map((entry) => entry.key) ?? []);
    expect(keys).toEqual([
      ["selector", "editFrameSelector"],
      ["selector", "editFrameSelector"],
      ["selector", "editFrameSelector"],
      ["selector", "editFrameSelector"],
      ["selector"],
      [],
    ]);
  });

  it("fetches nothing when no issue has an element", async () => {
    const fetch = vi.spyOn(globalThis, "fetch");
    const issues = [issueOf(undefined)];
    expect(await findNodes(issues, "/edit", async () => new Map())).toEqual(issues);
    expect(fetch).not.toHaveBeenCalled();
  });
});

describe("find, in Page Builder", () => {
  afterEach(() => document.body.replaceChildren());

  it("tries the selector of the edit frame, then the selector of the preview, then the marker", () => {
    document.body.innerHTML = `<div jahiatype="mainmodule"><main>
      <div jahiatype="module" path="/sites/a/news"><ul class="news"><li>Drop</li><li>Launch</li></ul></div>
    </main></div><div id="jahia-portal-root"><li>Overlay</li></div>`;
    const launch = document.querySelector(".news > li:nth-of-type(2)");
    const news = document.querySelector(".news");
    expect(
      find(document, { editFrameSelector: "ul.news > li:nth-of-type(2)", selector: "li" })?.element,
    ).toBe(launch);
    expect(find(document, { editFrameSelector: "ol > li", selector: "ul.news" })?.element).toBe(
      news,
    );
    expect(
      find(document, { editFrameSelector: "ol", selector: "[", nodePath: "/sites/a/news" })
        ?.element,
    ).toBe(document.querySelector('[path="/sites/a/news"]'));
    expect(find(document, { selector: "#jahia-portal-root > li" })).toBeNull();
  });
});
