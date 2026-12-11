const MARK = "content-governance-highlight";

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

function find(doc: Document, target: { selector?: string | null; nodePath?: string | null }) {
  if (target.selector) {
    try {
      const element = doc.querySelector(target.selector);
      if (element && !element.closest("#jahia-portal-root") && visible(element)) {
        return element;
      }
    } catch {
      // A selector of the preview that this document cannot parse marks nothing.
    }
  }
  if (target.nodePath) {
    const module = doc.querySelector(`[jahiatype="module"][path="${CSS.escape(target.nodePath)}"]`);
    if (module) {
      return visible(module) ? module : ([...module.children].find(visible) ?? null);
    }
  }
  return null;
}

export function highlight(
  doc: Document,
  target: { selector?: string | null; nodePath?: string | null },
): boolean {
  doc.querySelectorAll(`.${MARK}`).forEach((element) => {
    element.classList.remove(MARK);
    (element as HTMLElement).style.removeProperty("outline");
    (element as HTMLElement).style.removeProperty("outline-offset");
  });
  const element = find(doc, target);
  const view = doc.defaultView;
  if (!view || !(element instanceof view.HTMLElement)) {
    return false;
  }
  element.classList.add(MARK);
  element.style.setProperty("outline", "3px solid #e0182d", "important");
  element.style.setProperty("outline-offset", "2px");
  element.scrollIntoView({ behavior: "smooth", block: "center" });
  return true;
}
