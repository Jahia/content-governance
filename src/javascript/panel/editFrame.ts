import { cssPath, type ForeignIssue } from "./checks/page.ts";

/** The edit frame without its markers, and the marked element of each of its elements. */
export type EditFrame = { copy: Document; originals: ReadonlyMap<Element, Element> };

/** Where an issue of the preview lands in the edit frame: the paths of the markers around it, innermost first. */
export type Place = { paths: string[]; editFrameSelector: string };

export type NodeUuids = (paths: readonly string[]) => Promise<ReadonlyMap<string, string>>;

const PAGE = new Set(["HTML", "BODY"]);

// The edit frame changes the scripts and the styles, and a parsed noscript holds elements, not text.
const HIDDEN = "script, style, noscript, template";

export function textOf(element: Element): string {
  const walker = element.ownerDocument.createTreeWalker(element, NodeFilter.SHOW_TEXT, {
    acceptNode: (node) =>
      node.parentElement?.closest(HIDDEN) ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT,
  });
  let text = "";
  while (walker.nextNode()) {
    text += walker.currentNode.nodeValue;
  }
  return text.replace(/\s+/g, " ").trim();
}

export function parseEditFrame(html: string): EditFrame {
  const marked = Document.parseHTMLUnsafe(html);
  // The id of a marker, module<uuid>, changes at each render.
  marked.querySelectorAll("[jahiatype][id]").forEach((marker) => marker.removeAttribute("id"));
  const copy = marked.cloneNode(true) as Document;
  const originals = new Map<Element, Element>();
  const from = marked.createTreeWalker(marked, NodeFilter.SHOW_ELEMENT);
  const to = copy.createTreeWalker(copy, NodeFilter.SHOW_ELEMENT);
  while (from.nextNode() && to.nextNode()) {
    originals.set(to.currentNode as Element, from.currentNode as Element);
  }
  for (const marker of [...copy.querySelectorAll("[jahiatype]")].reverse()) {
    marker.replaceWith(...marker.childNodes);
  }
  return { copy, originals };
}

function single(doc: Document, selector: string): Element | null {
  try {
    const found = doc.querySelectorAll(selector);
    return found.length === 1 ? found[0] : null;
  } catch {
    return null;
  }
}

// The edit frame points its links to itself.
const asPreview = (value: string) => value.replace("/cms/editframe/", "/cms/render/");

const isTwin = (candidate: Element, element: Element) =>
  candidate.tagName === element.tagName &&
  candidate.attributes.length === element.attributes.length &&
  [...candidate.attributes].every(
    ({ name, value }) => element.getAttribute(name) === asPreview(value),
  ) &&
  textOf(candidate) === textOf(element);

/** The element of the copy that stands for an element of the preview, or null for the main resource. */
export function matchElement(copy: Document, element: Element, selector: string): Element | null {
  if (PAGE.has(element.tagName)) {
    return null;
  }
  const same = single(copy, selector);
  if (same?.tagName === element.tagName && textOf(same) === textOf(element)) {
    return same;
  }
  // The text of a parent includes what the scripts of the preview built.
  let first: Element | null = null;
  for (
    let parent = element.parentElement;
    parent && !PAGE.has(parent.tagName);
    parent = parent.parentElement
  ) {
    const found = single(copy, cssPath(parent));
    if (found?.tagName !== parent.tagName) {
      continue;
    }
    const twins = [...found.getElementsByTagName(element.tagName)].filter((candidate) =>
      isTwin(candidate, element),
    );
    if (twins.length === 1) {
      return twins[0];
    }
    first ??= found;
  }
  return first;
}

/** The paths of the markers that may name the node of an element, up to the main resource. */
export function markerPaths(element: Element): string[] {
  const paths: string[] = [];
  for (
    let marker = element.closest("[jahiatype]");
    marker && marker.getAttribute("jahiatype") !== "mainmodule";
    marker = marker.parentElement?.closest("[jahiatype]") ?? null
  ) {
    const path = marker.getAttribute("path");
    if (marker.getAttribute("jahiatype") === "module" && path?.startsWith("/")) {
      paths.push(path);
    }
  }
  return paths;
}

export function place(frame: EditFrame, element: Element, selector: string): Place | null {
  const match = matchElement(frame.copy, element, selector);
  const original = match ? frame.originals.get(match) : undefined;
  return original ? { paths: markerPaths(original), editFrameSelector: cssPath(original) } : null;
}

const selectorOf = (issue: ForeignIssue) =>
  issue.locator?.find((entry) => entry.key === "selector")?.value;

/** Points each issue of an element to the node that renders it, and adds its locator in the edit frame. */
export async function findNodes(
  issues: readonly ForeignIssue[],
  url: string,
  nodeUuids: NodeUuids,
  signal?: AbortSignal,
): Promise<ForeignIssue[]> {
  if (!issues.some((issue) => issue.element)) {
    return [...issues];
  }
  const frame = parseEditFrame(await readEditFrame(url, signal));
  const places = issues.map((issue) => {
    const selector = selectorOf(issue);
    return issue.element && selector ? place(frame, issue.element, selector) : null;
  });
  const paths = [...new Set(places.flatMap((found) => found?.paths ?? []))];
  const uuids = paths.length > 0 ? await nodeUuids(paths) : new Map<string, string>();
  return issues.map((issue, index) => {
    const found = places[index];
    if (!found) {
      return issue;
    }
    const path = found.paths.find((candidate) => uuids.has(candidate));
    return {
      ...issue,
      nodeUuid: (path && uuids.get(path)) || issue.nodeUuid,
      locator: [
        ...(issue.locator ?? []),
        { key: "editFrameSelector", value: found.editFrameSelector },
      ],
    };
  });
}

export const editFrameUrl = (path: string, language: string) =>
  `${window.contextJsParameters?.contextPath ?? ""}/cms/editframe/default/${language}${path}.html?redirect=false`;

const FETCH_TIMEOUT = 60_000;

async function readEditFrame(url: string, signal?: AbortSignal): Promise<string> {
  const timeout = AbortSignal.timeout(FETCH_TIMEOUT);
  const response = await fetch(url, {
    credentials: "same-origin",
    signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
  });
  if (!response.ok) {
    throw new Error(`The edit frame did not render: ${response.status}`);
  }
  return response.text();
}

/** The paths of the markers of a document, each the first time it appears: a list comes before its children. */
export function pageOrder(doc: Document): string[] {
  const paths = new Set<string>();
  for (const marker of doc.querySelectorAll('[jahiatype="module"][path]')) {
    const path = marker.getAttribute("path");
    if (path?.startsWith("/")) {
      paths.add(path);
    }
  }
  return [...paths];
}

export async function fetchPageOrder(path: string, language: string): Promise<string[]> {
  return pageOrder(Document.parseHTMLUnsafe(await readEditFrame(editFrameUrl(path, language))));
}
