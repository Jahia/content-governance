import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { closeOpenedBox, hoverBox, openBox, unhoverBox } from "./pageBuilderBox.ts";

let frame: HTMLIFrameElement;
let doc: Document;
let events: Event[];

beforeEach(() => {
  frame = document.createElement("iframe");
  document.body.append(frame);
  doc = frame.contentDocument as Document;
  doc.body.innerHTML = `<div id="module1" jahiatype="module" path="/sites/a/news">News</div>
    <a href="#link"><div id="module2" jahiatype="module" path="/sites/a/link">Link</div></a>`;
  events = [];
  for (const element of doc.querySelectorAll("[jahiatype]")) {
    for (const type of ["click", "mouseenter", "mouseleave"]) {
      element.addEventListener(type, (event) => events.push(event));
    }
  }
  doc.addEventListener("keydown", (event) => events.push(event));
});

afterEach(() => {
  closeOpenedBox();
  unhoverBox();
  frame.remove();
});

const renderHeader = (id: string) =>
  setTimeout(() => {
    doc.body.insertAdjacentHTML(
      "beforeend",
      `<div id="jahia-portal-root"><header jahiatype="header" data-jahia-id="${id}" data-clicked="true"></header></div>`,
    );
  });

describe("openBox", () => {
  it("clicks the element of the node once, in the realm of the frame, and closes with Escape", async () => {
    doc.getElementById("module1")?.addEventListener("click", () => renderHeader("module1"));
    expect(await openBox(doc, "/sites/a/news")).toBe(true);
    expect(await openBox(doc, "/sites/a/news")).toBe(true);
    expect(events).toHaveLength(1);
    const [click] = events as MouseEvent[];
    expect(click).toBeInstanceOf(doc.defaultView?.MouseEvent as typeof MouseEvent);
    expect(click).not.toBeInstanceOf(MouseEvent);
    expect([click.type, click.detail, click.bubbles, click.cancelable]).toEqual([
      "click",
      1,
      false,
      true,
    ]);
    closeOpenedBox();
    closeOpenedBox();
    expect(events).toHaveLength(2);
    const escape = events[1] as KeyboardEvent;
    expect(escape).toBeInstanceOf(doc.defaultView?.KeyboardEvent as typeof KeyboardEvent);
    expect([escape.type, escape.key]).toEqual(["keydown", "Escape"]);
  });

  it("clicks nothing in a link, and answers false when no box opens", async () => {
    expect(await openBox(doc, "/sites/a/link")).toBe(false);
    expect(events).toHaveLength(0);
    expect(doc.defaultView?.location.hash).toBe("");
    expect(await openBox(doc, "/sites/a/news")).toBe(false);
    expect(events.map((event) => event.type)).toEqual(["click"]);
    closeOpenedBox();
    expect(events).toHaveLength(1);
  });
});

describe("hoverBox", () => {
  it("enters the element of the node, and leaves it toward the body", () => {
    hoverBox(doc, "/sites/a/news", "#f44053");
    unhoverBox();
    unhoverBox();
    expect(events.map((event) => event.type)).toEqual(["mouseenter", "mouseleave"]);
    expect(events[0]).toBeInstanceOf(doc.defaultView?.MouseEvent as typeof MouseEvent);
    expect((events[1] as MouseEvent).relatedTarget).toBe(doc.body);
  });

  it("colors the outline of the hovered box of the node, but not of a box that is open", () => {
    const box = (path: string, clicked: boolean) =>
      `<div data-sel-role="page-builder-box" data-jahia-path="${path}" data-box-hovered="true"
        data-box-clicked="${clicked}"><div style="--color:#63d1ff;outline:2px dashed var(--color)"></div></div>`;
    doc.body.insertAdjacentHTML(
      "beforeend",
      box("/sites/a/news", false) + box("/sites/a/link", true),
    );
    const outline = (path: string) =>
      getComputedStyle(doc.querySelector(`[data-jahia-path="${path}"] > div`) as Element)
        .outlineColor;
    hoverBox(doc, "/sites/a/news", "#f44053");
    hoverBox(doc, "/sites/a/news", "#f44053");
    expect(doc.querySelectorAll("style")).toHaveLength(1);
    expect(outline("/sites/a/news")).toBe("rgb(244, 64, 83)");
    hoverBox(doc, "/sites/a/link", "#ffbb00");
    expect(outline("/sites/a/news")).toBe("rgb(99, 209, 255)");
    expect(outline("/sites/a/link")).toBe("rgb(99, 209, 255)");
    unhoverBox();
    expect(doc.querySelectorAll("style")).toHaveLength(0);
  });
});
