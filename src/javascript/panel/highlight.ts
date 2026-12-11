import type { Locators, Marked } from "../issues/showInPage.ts";

const MARK = "content-governance-highlight";
const BORDER = 3;
const GAP = 2;
// The frame of Page Builder does not load the variables of Moonstone: the container takes its warning color.
const COLORS = { element: "#e0182d", container: "#ffbb00" };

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
export function highlight(doc: Document, target: Locators): Marked {
  doc.getElementById(MARK)?.remove();
  const view = doc.defaultView;
  const found = find(doc, target);
  if (!view || !found) {
    return null;
  }
  const { box, marked } = found;
  const page = doc.scrollingElement ?? doc.documentElement;
  const offset = BORDER + GAP;
  // Past the scrollable area of the page, the box would widen it.
  const left = Math.max(box.left - offset, -view.scrollX);
  const top = Math.max(box.top - offset, -view.scrollY);
  const right = Math.min(box.right + offset, page.scrollWidth - view.scrollX);
  const bottom = Math.min(box.bottom + offset, page.scrollHeight - view.scrollY);
  const mark = doc.createElement("div");
  mark.id = MARK;
  mark.setAttribute("aria-hidden", "true");
  mark.style.cssText = `position:absolute;top:0;left:0;z-index:2147483647;box-sizing:border-box;border:${BORDER}px solid ${COLORS[marked]};pointer-events:none`;
  doc.body.append(mark);
  // The body can be positioned: the corner of the box at 0, 0 gives the origin of its coordinates.
  const origin = mark.getBoundingClientRect();
  mark.style.top = `${top - origin.top}px`;
  mark.style.left = `${left - origin.left}px`;
  mark.style.width = `${right - left}px`;
  mark.style.height = `${bottom - top}px`;
  mark.scrollIntoView({ behavior: "smooth", block: "center" });
  return marked;
}
