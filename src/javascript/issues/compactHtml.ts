const OPENING_TAG =
  /<([a-zA-Z][\w-]*)(?:\s+[^\s"'>/=]+(?:\s*=\s*(?:"[^"]*"|'[^']*'|[^\s"'>]+))?)*\s*(\/?)>/g;

/**
 * The markup of an issue without the attributes of its tags and without comments, such as the empty
 * ones that React leaves between texts: `<a href="…">Fees</a>` reads `<a>Fees</a>`.
 */
export const compactHtml = (html: string) =>
  html.replace(/<!--[\s\S]*?-->/g, "").replace(OPENING_TAG, "<$1$2>");
