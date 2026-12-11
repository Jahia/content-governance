const OPENING_TAG =
  /<([a-zA-Z][\w-]*)(?:\s+[^\s"'>/=]+(?:\s*=\s*(?:"[^"]*"|'[^']*'|[^\s"'>]+))?)*\s*(\/?)>/g;

/** Whitespace as a browser renders it: one space, none at the start or at the end of an element. */
export const collapseSpace = (html: string) =>
  html
    .replace(/\s+/g, " ")
    .replace(/(<[a-zA-Z][\w-]*\/?>) | (<\/)/g, "$1$2")
    .trim();

/**
 * The markup of an issue on one line, without the attributes of its tags and without comments, such as
 * the empty ones that React leaves between texts: `<a href="…">\n  Fees\n</a>` reads `<a>Fees</a>`.
 */
export const compactHtml = (html: string) =>
  collapseSpace(html.replace(/<!--[\s\S]*?-->/g, "").replace(OPENING_TAG, "<$1$2>"));
