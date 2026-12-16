const CODE = "script, style, noscript, template";

/** Whitespace as a browser renders it: one space, none at the start or at the end of an element. */
export const collapseSpace = (html: string) =>
  html
    .replace(/\s+/g, " ")
    .replace(/(<[a-zA-Z][\w-]*\/?>) | (<\/)/g, "$1$2")
    .trim();

/** The markup of the nodes without their attributes, their comments and the code of scripts and styles. */
export function strippedHtml(nodes: readonly Node[]): string {
  const doc = nodes[0]?.ownerDocument ?? document;
  const box = doc.createElement("div");
  box.append(...nodes.map((node) => node.cloneNode(true)));
  const comments = doc.createTreeWalker(box, NodeFilter.SHOW_COMMENT);
  const found: Comment[] = [];
  while (comments.nextNode()) {
    found.push(comments.currentNode as Comment);
  }
  for (const comment of found) {
    comment.remove();
  }
  for (const code of box.querySelectorAll(CODE)) {
    code.replaceWith(doc.createElement(code.localName));
  }
  for (const element of box.querySelectorAll("*")) {
    for (const name of element.getAttributeNames()) {
      element.removeAttribute(name);
    }
  }
  return box.innerHTML;
}

/**
 * The markup of an issue on one line, without the attributes of its tags and without comments, such as
 * the empty ones that React leaves between texts: `<a href="…">\n  Fees\n</a>` reads `<a>Fees</a>`.
 */
export function compactHtml(html: string): string {
  const template = document.createElement("template");
  template.innerHTML = html;
  const compact = collapseSpace(strippedHtml([...template.content.childNodes]));
  if (!html.endsWith("…") || compact.includes("…")) {
    return compact;
  }
  // The parser drops a tag that the size limit cut.
  return compact ? `${compact}…` : collapseSpace(html);
}
