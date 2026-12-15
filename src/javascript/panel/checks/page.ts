import { collapseSpace } from "../../issues/compactHtml.ts";

export type ForeignCheckGroup = {
  uuid: string;
  nodeType: string;
  checks: readonly ({ id: string } | null)[];
  properties: readonly ({ key: string; value: string | null } | null)[];
};

type Entry = { key: string; value: string };

export type ForeignIssue = {
  groupUuid: string;
  checkId: string;
  nodeUuid: string;
  locator?: Entry[];
  data: Entry[];
  /** The element in the preview: it finds the node in the edit frame, and is never sent. */
  element?: Element;
};

export type Page = {
  win: Window;
  doc: Document;
  url: string;
  language: string;
  nodeUuid: string;
};

// The limit of a value of ForeignShape and AxeInspector on the server.
export const MAX_LENGTH = 2000;

export const clip = (value: string, max = MAX_LENGTH) =>
  value.length > max ? `${value.slice(0, max - 1)}…` : value;

export const enabledChecks = (group: ForeignCheckGroup) =>
  group.checks.flatMap((check) => (check ? [check.id] : []));

// The server sends every setting with its default: a missing one fails the group.
export function setting(group: ForeignCheckGroup, key: string): number {
  const raw = group.properties.find((entry) => entry?.key === key)?.value?.trim();
  const value = raw ? Number(raw) : Number.NaN;
  if (!Number.isFinite(value)) {
    throw new Error(`CheckGroup ${group.uuid} has no setting ${key}`);
  }
  return value;
}

// The characters of the markup that the panel shows, its tags without attributes, before the cut.
export const MARKUP_LENGTH = 48;
const ATTRIBUTE_LENGTH = 80;
const START_TAG_LENGTH = 400;
const VOID = new Set([
  "area",
  "base",
  "br",
  "col",
  "embed",
  "hr",
  "img",
  "input",
  "link",
  "meta",
  "source",
  "track",
  "wbr",
]);
const CODE = new Set(["script", "style", "noscript", "template"]);

/**
 * The markup of an element as the panel shows it: its start tag with its attributes, which only the
 * tooltip shows, then its content on one line, without attributes and comments, cut with … past
 * MARKUP_LENGTH characters.
 */
export function markup(element: Element): string {
  const compact = collapseSpace(compactOf(element, 2 * MARKUP_LENGTH));
  const short = compact.length > MARKUP_LENGTH ? cut(compact, MARKUP_LENGTH) : compact;
  return startTag(element) + short.slice(element.localName.length + 2);
}

function startTag(element: Element): string {
  let tag = `<${element.localName}`;
  for (const { name, value } of element.attributes) {
    if (tag.length > START_TAG_LENGTH) {
      tag += " …";
      break;
    }
    const shown = clip(value.replace(/\s+/g, " "), ATTRIBUTE_LENGTH).replaceAll('"', "&quot;");
    tag += value ? ` ${name}="${shown}"` : ` ${name}`;
  }
  return `${tag}>`;
}

// Stops past the limit: the whitespace of each text is collapsed already, so the rest is never shown.
function compactOf(element: Element, limit: number): string {
  let html = "";
  const write = (node: Node) => {
    if (html.length > limit) {
      return;
    }
    if (node.nodeType === Node.TEXT_NODE) {
      html += (node.nodeValue ?? "").replace(/\s+/g, " ").replaceAll("<", "&lt;");
    } else if (node.nodeType === Node.ELEMENT_NODE) {
      const tag = (node as Element).localName;
      html += `<${tag}>`;
      if (!VOID.has(tag)) {
        if (!CODE.has(tag)) {
          node.childNodes.forEach(write);
        }
        html += `</${tag}>`;
      }
    }
  };
  write(element);
  return html;
}

// Before a tag that the bound splits, else at the last space of a word that it splits.
function cut(html: string, max: number): string {
  let end = max;
  const tag = html.lastIndexOf("<", end - 1);
  const text = html.lastIndexOf(">", end - 1);
  if (tag > text) {
    end = tag;
  } else if (/[^\s<]/.test(html.charAt(end)) && /[^\s>]/.test(html.charAt(end - 1))) {
    const space = html.lastIndexOf(" ", end - 1);
    end = space > text ? space : end;
  }
  return `${html.slice(0, end).trimEnd()}…`;
}

export function cssPath(element: Element): string {
  const parts: string[] = [];
  let current: Element | null = element;
  while (current && current.nodeType === 1) {
    if (
      current.id &&
      current.ownerDocument.querySelectorAll(`#${CSS.escape(current.id)}`).length === 1
    ) {
      parts.unshift(`#${CSS.escape(current.id)}`);
      break;
    }
    const tag = current.tagName.toLowerCase();
    const parent: Element | null = current.parentElement;
    if (!parent) {
      parts.unshift(tag);
      break;
    }
    const same = [...parent.children].filter((child) => child.tagName === current?.tagName);
    parts.unshift(same.length > 1 ? `${tag}:nth-of-type(${same.indexOf(current) + 1})` : tag);
    current = parent;
  }
  return clip(parts.join(" > "));
}

export function issue(
  group: ForeignCheckGroup,
  checkId: string,
  page: Page,
  data: Record<string, string | number>,
  element?: Element,
): ForeignIssue {
  return {
    groupUuid: group.uuid,
    checkId,
    nodeUuid: page.nodeUuid,
    ...(element ? { locator: [{ key: "selector", value: cssPath(element) }], element } : {}),
    data: Object.entries(data).map(([key, value]) => ({ key, value: clip(String(value)) })),
  };
}
