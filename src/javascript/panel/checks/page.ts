import { collapseSpace, strippedHtml } from "../../issues/compactHtml.ts";

export type ForeignCheckGroup = {
  uuid: string;
  nodeType: string;
  checks: readonly ({ id: string; threshold?: unknown } | null)[];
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

// The server sends the threshold of every graded check that is on: a missing one fails the group.
export function threshold(group: ForeignCheckGroup, checkId: string): number {
  const value = Number(
    group.checks.find((check) => check?.id === checkId)?.threshold ?? Number.NaN,
  );
  if (!Number.isFinite(value)) {
    throw new Error(`CheckGroup ${group.uuid} has no threshold for ${checkId}`);
  }
  return value;
}

export const MARKUP_LENGTH = 48;
const ATTRIBUTE_LENGTH = 80;
const START_TAG_LENGTH = 400;

export function markup(element: Element): string {
  const compact = collapseSpace(strippedHtml([element]));
  const short = compact.length > MARKUP_LENGTH ? cut(compact, MARKUP_LENGTH) : compact;
  return startTag(element) + short.slice(element.localName.length + 2);
}

function startTag(element: Element): string {
  const shell = element.cloneNode(false) as Element;
  for (const name of shell.getAttributeNames()) {
    shell.removeAttribute(name);
  }
  let more = false;
  for (const { name, value } of element.attributes) {
    if (shell.outerHTML.length > START_TAG_LENGTH) {
      more = true;
      break;
    }
    shell.setAttribute(name, clip(value.replace(/\s+/g, " "), ATTRIBUTE_LENGTH));
  }
  const html = shell.outerHTML;
  const end = `</${shell.localName}>`;
  const tag = html.endsWith(end) ? html.slice(0, -end.length) : html;
  return more ? `${tag.slice(0, -1)} …>` : tag;
}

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
