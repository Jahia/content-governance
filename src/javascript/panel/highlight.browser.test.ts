import { afterEach, describe, expect, it } from "vitest";
import { highlight, hover, show, unhover } from "./highlight.ts";

afterEach(() => {
  unhover();
  document.body.replaceChildren();
  document.body.removeAttribute("style");
});

const box = (selector: string) =>
  (document.querySelector(selector) as Element).getBoundingClientRect();

const mark = () => document.getElementById("content-governance-highlight");

const frame = (id = "content-governance-highlight") => {
  const { left, top, width, height } = box(`#${id}`);
  return [left, top, width, height];
};

const around = (selector: string) => {
  const { left, top, width, height } = box(selector);
  return [left - 4, top - 4, width + 8, height + 8];
};

const line = (drawn = mark()) => {
  const { borderTopStyle, borderTopWidth, borderTopColor } = getComputedStyle(drawn as Element);
  return `${borderTopStyle} ${borderTopWidth} ${borderTopColor}`;
};

describe("highlight", () => {
  it("marks an element that an ancestor clips with a box of the body, and only the last one", () => {
    document.body.style.cssText = "position:relative;margin:15px";
    document.body.innerHTML = `<header style="overflow:hidden;height:40px;margin-top:30px">
      <a id="logo" href="/" style="display:inline-block;width:120px;height:40px"><img alt=""></a>
    </header><p id="next">Next</p>`;
    expect(highlight(document, { selector: "#logo" }, "MAJOR")).toBe("element");
    const marks = () => document.querySelectorAll("#content-governance-highlight");
    expect(frame()).toEqual(around("#logo"));
    expect(line()).toBe("solid 3px rgb(244, 64, 83)");
    expect(highlight(document, { selector: "#next" }, "MINOR")).toBe("element");
    expect(line()).toBe("solid 3px rgb(255, 187, 0)");
    expect(marks()).toHaveLength(1);
    expect(highlight(document, { selector: "#missing" }, "MAJOR")).toBeNull();
    expect(marks()).toHaveLength(0);
  });

  it("marks the part of an element that its ancestors show, without widening the page", () => {
    document.body.innerHTML = `<div id="carousel" style="overflow:hidden;width:300px;height:50px;margin:20px">
      <div id="wrapper" style="width:3000px;height:50px;margin-left:-100px"></div>
    </div><header id="header" style="height:40px"></header>`;
    const width = document.documentElement.scrollWidth;
    expect(highlight(document, { selector: "#wrapper" }, "MAJOR")).toBe("element");
    const carousel = box("#carousel");
    const drawn = box("#content-governance-highlight");
    expect([drawn.left, drawn.width]).toEqual([carousel.left - 4, carousel.width + 8]);
    expect(highlight(document, { selector: "#header" }, "MAJOR")).toBe("element");
    expect(box("#content-governance-highlight").right).toBe(width);
    expect(document.documentElement.scrollWidth).toBe(width);
  });

  it("marks the nearest ancestor that shows an element of a collapsed menu, in the blue of Jahia", () => {
    document.body.style.margin = "20px";
    document.body.innerHTML = `<div jahiatype="mainmodule" path="/sites/digitall/home">
      <header style="height:80px"><div id="container" style="height:60px">
        <div style="display:none"><ul><li><a id="caret" href="#">&nbsp;<i></i></a></li></ul></div>
      </div></header>
    </div>`;
    expect(highlight(document, { selector: "#caret" }, "MAJOR")).toBe("container");
    expect(frame()).toEqual(around("#container"));
    expect(line()).toBe("solid 3px rgb(0, 160, 227)");
  });

  it("marks the part of its container that shows an element that ancestors clip entirely", () => {
    document.body.style.margin = "20px";
    document.body.innerHTML = `<div id="carousel" style="overflow:hidden;width:300px;height:50px">
      <div style="display:flex;width:3000px;height:50px">
        <div style="flex:none;width:300px"></div><div id="slide" style="flex:none;width:300px"></div>
      </div>
    </div>`;
    expect(highlight(document, { selector: "#slide" }, "MAJOR")).toBe("container");
    expect(frame()).toEqual(around("#carousel"));
  });

  it("marks what an element of no size shows, such as a link around a floated icon", () => {
    document.body.style.margin = "20px";
    document.body.innerHTML = `<div style="overflow:hidden"><a id="link" href="#"><i id="icon"
      style="float:left;width:55px;height:55px"></i></a><p>How to use this demo</p></div>`;
    expect(box("#link").width).toBe(0);
    expect(highlight(document, { selector: "#link" }, "MAJOR")).toBe("element");
    expect(frame()).toEqual(around("#icon"));
  });

  it("climbs no higher than the body or the marker of the main resource", () => {
    document.body.innerHTML = `<nav style="display:none"><a id="top" href="#">Top</a></nav>
      <div jahiatype="mainmodule" path="/sites/digitall/home"><p>Page</p>
        <nav style="display:none"><a id="menu" href="#">Menu</a></nav>
      </div>`;
    expect(highlight(document, { selector: "#top" }, "MAJOR")).toBeNull();
    expect(highlight(document, { selector: "#menu" }, "MAJOR")).toBeNull();
    expect(mark()).toBeNull();
  });

  it("prefers a later match of the selector that shows to a first one that is hidden", () => {
    document.body.style.margin = "20px";
    document.body.innerHTML = `<nav style="display:none"><a class="more" href="#">More</a></nav>
      <footer><a id="shown" class="more" href="#">More</a></footer>`;
    expect(highlight(document, { selector: ".more" }, "MAJOR")).toBe("element");
    expect(frame()).toEqual(around("#shown"));
  });
});

describe("show", () => {
  it("marks a node that Page Builder opens no box for, such as one in a link, and an element", async () => {
    document.body.style.margin = "20px";
    document.body.innerHTML = `<a href="#company"><div id="company" jahiatype="module" path="/sites/a/company"
      style="height:40px"></div></a><div jahiatype="module" path="/sites/a/text"><p id="text">Text</p></div>`;
    expect(await show(document, { nodePath: "/sites/a/company" }, "MINOR")).toBe("element");
    expect(frame()).toEqual(around("#company"));
    expect(line()).toBe("solid 3px rgb(255, 187, 0)");
    expect(location.hash).toBe("");
    expect(await show(document, { selector: "#text", nodePath: "/sites/a/text" }, "MAJOR")).toBe(
      "element",
    );
    expect(frame()).toEqual(around("#text"));
  });
});

describe("the mark of Show", () => {
  it("is tinted and haloed, and pings once the page stops scrolling", async () => {
    document.body.innerHTML = `<p id="shown">Shown</p>`;
    expect(highlight(document, { selector: "#shown" }, "MAJOR")).toBe("element");
    const style = getComputedStyle(mark() as Element);
    expect(style.backgroundColor).toBe("rgba(244, 64, 83, 0.1)");
    expect(style.boxShadow).toContain("rgba(244, 64, 83, 0.3)");
    expect(mark()?.children).toHaveLength(0);
    await new Promise((resolve) => setTimeout(resolve, 300));
    const ring = mark()?.firstElementChild;
    expect(ring?.getAnimations()).toHaveLength(1);
  });
});

describe("hover", () => {
  it("marks an element with a mark of its own, without scrolling, and keeps the mark of Show", () => {
    document.body.style.margin = "20px";
    document.body.innerHTML = `<p id="shown">Shown</p>
      <div jahiatype="module" path="/sites/a/news"><p>News</p></div>
      <div style="height:3000px"></div><p id="far">Far</p>`;
    const hovered = () => document.getElementById("content-governance-hover");
    expect(highlight(document, { selector: "#shown" }, "MAJOR")).toBe("element");
    expect(scrollY).toBe(0);
    hover(document, { selector: "#far" }, "MINOR");
    expect(scrollY).toBe(0);
    expect(frame("content-governance-hover")).toEqual(around("#far"));
    expect(line(hovered())).toBe("dashed 2px rgb(255, 187, 0)");
    hover(document, { nodePath: "/sites/a/news" }, "MAJOR");
    expect(hovered()).toBeNull();
    hover(document, { selector: "#far" }, "MAJOR");
    unhover();
    expect(hovered()).toBeNull();
    expect(frame()).toEqual(around("#shown"));
  });
});
