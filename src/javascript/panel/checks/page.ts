export type ForeignRule = {
  uuid: string;
  nodeType: string;
  checks: readonly ({ id: string } | null)[];
  properties: readonly ({ key: string; value: string | null } | null)[];
};

type Entry = { key: string; value: string };

export type ForeignIssue = {
  ruleUuid: string;
  checkId: string;
  nodeUuid: string;
  locator?: Entry[];
  data: Entry[];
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

export const enabledChecks = (rule: ForeignRule) =>
  rule.checks.flatMap((check) => (check ? [check.id] : []));

// The server sends every setting with its default: a missing one fails the rule.
export function setting(rule: ForeignRule, key: string): number {
  const raw = rule.properties.find((entry) => entry?.key === key)?.value?.trim();
  const value = raw ? Number(raw) : Number.NaN;
  if (!Number.isFinite(value)) {
    throw new Error(`Rule ${rule.uuid} has no setting ${key}`);
  }
  return value;
}

export function opening(element: Element): string {
  const html = element.outerHTML;
  const end = html.indexOf(">");
  return clip(end < 0 ? html : html.slice(0, end + 1), 200);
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
  rule: ForeignRule,
  checkId: string,
  page: Page,
  data: Record<string, string | number>,
  element?: Element,
): ForeignIssue {
  return {
    ruleUuid: rule.uuid,
    checkId,
    nodeUuid: page.nodeUuid,
    ...(element ? { locator: [{ key: "selector", value: cssPath(element) }] } : {}),
    data: Object.entries(data).map(([key, value]) => ({ key, value: clip(String(value)) })),
  };
}
