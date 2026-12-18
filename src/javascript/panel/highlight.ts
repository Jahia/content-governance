import type { Severity } from "../issues/model.ts";
import type { Locators, Marked } from "../issues/showInPage.ts";
import { closeOpenedBox, hoverBox, openBox, unhoverBox } from "./pageBuilderBox.ts";

const MARK = "content-governance-highlight";
const HOVER = "content-governance-hover";
const SHOWN = { line: 3, style: "solid" };
const HOVERED = { line: 2, style: "dashed" };
type Look = typeof SHOWN;
// From the element to the outer edge of a mark.
const OFFSET = 4;
// The frame of Page Builder does not load the variables of Moonstone: its danger, warning and accent, written out.
const COLORS = { MAJOR: "#f44053", MINOR: "#ffbb00", container: "#00a0e3" };

const colorOf = (marked: Marked, severity: Severity) =>
  marked === "container" ? COLORS.container : severity === "MAJOR" ? COLORS.MAJOR : COLORS.MINOR;

export function editFrameDocument(path: string, language: string): Document | null {
  const frame = document.querySelector<HTMLIFrameElement>(
    'iframe[data-sel-role="page-builder-frame-active"]',
  );
  try {
    const doc = frame?.contentDocument;
    if (!doc?.body) {
      return null;
    }
    return decodeURIComponent(doc.location.pathname).endsWith(`/${language}${path}.html`)
      ? doc
      : null;
  } catch {
    return null;
  }
}

export const visible = (element: Element) => {
  const box = element.getBoundingClientRect();
  return (
    box.width > 0 &&
    box.height > 0 &&
    element.checkVisibility?.({ visibilityProperty: true, opacityProperty: true }) !== false
  );
};

type Box = { left: number; top: number; right: number; bottom: number };

// The part of the element that its ancestors show, null when they hide all of it.
function clippedBox(element: Element, view: Window): Box | null {
  if (!visible(element)) {
    return null;
  }
  let box: Box = element.getBoundingClientRect();
  const body = element.ownerDocument.body;
  for (
    let parent = element.parentElement;
    parent && parent !== body;
    parent = parent.parentElement
  ) {
    if (view.getComputedStyle(parent).overflow !== "visible") {
      const clip = parent.getBoundingClientRect();
      box = {
        left: Math.max(box.left, clip.left),
        top: Math.max(box.top, clip.top),
        right: Math.min(box.right, clip.right),
        bottom: Math.min(box.bottom, clip.bottom),
      };
      if (box.right <= box.left || box.bottom <= box.top) {
        return null;
      }
    }
  }
  return box;
}

// A link of no size around a floated icon shows its icon: an element shows what its descendants show.
function shownBox(element: Element, view: Window): Box | null {
  const own = clippedBox(element, view);
  if (own) {
    return own;
  }
  let all: Box | null = null;
  for (const descendant of element.querySelectorAll("*")) {
    const box = clippedBox(descendant, view);
    if (box) {
      all = all
        ? {
            left: Math.min(all.left, box.left),
            top: Math.min(all.top, box.top),
            right: Math.max(all.right, box.right),
            bottom: Math.max(all.bottom, box.bottom),
          }
        : box;
    }
  }
  return all;
}

function select(doc: Document, selector: string | null | undefined): Element[] {
  if (!selector) {
    return [];
  }
  try {
    return [...doc.querySelectorAll(selector)].filter(
      (element) => !element.closest("#jahia-portal-root"),
    );
  } catch {
    // A selector of the preview that this document cannot parse marks nothing.
    return [];
  }
}

function marker(doc: Document, nodePath: string | null | undefined): Element[] {
  const module = nodePath
    ? doc.querySelector(`[jahiatype="module"][path="${CSS.escape(nodePath)}"]`)
    : null;
  return module ? [module] : [];
}

type Found = { element: Element; marked: NonNullable<Marked>; box: Box };

function locate(elements: readonly Element[], view: Window): Found | null {
  for (const element of elements) {
    const box = shownBox(element, view);
    if (box) {
      return { element, marked: "element", box };
    }
  }
  const first = elements[0];
  if (!first) {
    return null;
  }
  const body = first.ownerDocument.body;
  for (
    let parent = first.parentElement;
    parent &&
    parent !== body &&
    body.contains(parent) &&
    parent.getAttribute("jahiatype") !== "mainmodule";
    parent = parent.parentElement
  ) {
    const box = shownBox(parent, view);
    if (box) {
      return { element: parent, marked: "container", box };
    }
  }
  return null;
}

export function find(doc: Document, target: Locators): Found | null {
  const view = doc.defaultView;
  if (!view) {
    return null;
  }
  for (const elements of [
    select(doc, target.editFrameSelector),
    select(doc, target.selector),
    marker(doc, target.nodePath),
  ]) {
    const found = locate(elements, view);
    if (found) {
      return found;
    }
  }
  return null;
}

// An outline of the element would be clipped by an ancestor that hides its overflow: a box of the body marks it.
function draw(
  doc: Document,
  id: string,
  found: Found | null,
  severity: Severity,
  look: Look,
): HTMLElement | null {
  doc.getElementById(id)?.remove();
  const view = doc.defaultView;
  if (!view || !found) {
    return null;
  }
  const { box, marked } = found;
  const color = colorOf(marked, severity);
  const page = doc.scrollingElement ?? doc.documentElement;
  // Past the scrollable area of the page, the box would widen it.
  const left = Math.max(box.left - OFFSET, -view.scrollX);
  const top = Math.max(box.top - OFFSET, -view.scrollY);
  const right = Math.min(box.right + OFFSET, page.scrollWidth - view.scrollX);
  const bottom = Math.min(box.bottom + OFFSET, page.scrollHeight - view.scrollY);
  const mark = doc.createElement("div");
  mark.id = id;
  mark.setAttribute("aria-hidden", "true");
  mark.style.cssText = `position:absolute;top:0;left:0;z-index:2147483647;box-sizing:border-box;border:${look.line}px ${look.style} ${color};pointer-events:none`;
  if (look === SHOWN) {
    // Hexadecimal alphas: a tint of 10%, a halo of 30%.
    mark.style.background = `${color}1a`;
    mark.style.boxShadow = `0 0 0 4px ${color}4d`;
  }
  doc.body.append(mark);
  // The body can be positioned: the corner of the box at 0, 0 gives the origin of its coordinates.
  const origin = mark.getBoundingClientRect();
  mark.style.top = `${top - origin.top}px`;
  mark.style.left = `${left - origin.left}px`;
  mark.style.width = `${right - left}px`;
  mark.style.height = `${bottom - top}px`;
  return mark;
}

// A page with nothing to scroll fires no scrollend, and some browsers have none: a moment without scroll events ends
// the wait too.
function afterScroll(doc: Document, then: () => void) {
  const IDLE = 150;
  let timer = setTimeout(done, IDLE);
  function idle() {
    clearTimeout(timer);
    timer = setTimeout(done, IDLE);
  }
  function done() {
    clearTimeout(timer);
    doc.removeEventListener("scroll", idle, true);
    doc.removeEventListener("scrollend", done, true);
    then();
  }
  doc.addEventListener("scroll", idle, { capture: true, passive: true });
  doc.addEventListener("scrollend", done, true);
}

const stillness = (view: Window) => view.matchMedia("(prefers-reduced-motion: reduce)").matches;

function ping(mark: HTMLElement, color: string) {
  const view = mark.ownerDocument.defaultView;
  if (!mark.isConnected || !view || stillness(view)) {
    return;
  }
  const ring = mark.ownerDocument.createElement("div");
  ring.style.cssText = `position:absolute;inset:-${SHOWN.line}px;outline:3px solid ${color};opacity:0;pointer-events:none`;
  mark.append(ring);
  ring
    .animate(
      [
        { outlineOffset: "0px", opacity: 1 },
        { outlineOffset: "18px", opacity: 0 },
      ],
      { duration: 700, easing: "ease-out", iterations: 2 },
    )
    .finished.then(
      () => ring.remove(),
      () => ring.remove(),
    );
}

function drawShown(doc: Document, found: Found | null, severity: Severity): Marked {
  const mark = draw(doc, MARK, found, severity, SHOWN);
  if (mark && found) {
    if (!stillness(doc.defaultView as Window)) {
      mark.animate([{ opacity: 0 }, { opacity: 1 }], { duration: 150, easing: "ease-out" });
    }
    mark.scrollIntoView({ behavior: "smooth", block: "center" });
    afterScroll(doc, () => ping(mark, colorOf(found.marked, severity)));
  }
  return found?.marked ?? null;
}

export const highlight = (doc: Document, target: Locators, severity: Severity): Marked =>
  drawShown(doc, find(doc, target), severity);

// Page Builder has a box for the element of a node, not for an element inside it.
const boxPath = (found: Found | null) =>
  found?.marked === "element" && found.element.getAttribute("jahiatype") === "module"
    ? found.element.getAttribute("path")
    : null;

let shows = 0;

/** Opens the box of the node that Show finds in Page Builder, else marks what it finds. */
export async function show(doc: Document, target: Locators, severity: Severity): Promise<Marked> {
  const shown = ++shows;
  const found = find(doc, target);
  const path = boxPath(found);
  if (found && path) {
    doc.getElementById(MARK)?.remove();
    if (await openBox(doc, path)) {
      if (shown === shows) {
        found.element.scrollIntoView({ behavior: "smooth", block: "center" });
      }
      return found.marked;
    }
    // A later Show has drawn its own mark.
    if (shown !== shows) {
      return found.marked;
    }
  }
  closeOpenedBox();
  return drawShown(doc, found, severity);
}

let hoverMark: HTMLElement | null = null;

/** Shows what Show finds without scrolling to it: hovers the box of a node, else draws a mark of its own. */
export function hover(doc: Document, target: Locators, severity: Severity): void {
  unhover();
  const found = find(doc, target);
  const path = boxPath(found);
  if (path) {
    hoverBox(doc, path, colorOf("element", severity));
  } else {
    hoverMark = draw(doc, HOVER, found, severity, HOVERED);
  }
}

export function unhover(): void {
  unhoverBox();
  hoverMark?.remove();
  hoverMark = null;
}
