// HACK: jContent 3.8.2 has no API to open or hover a box of Page Builder: these functions fake the mouse on the element of a node, and restyle its hovered box.

const WAIT = 300;
const HOVER_COLOR = "content-governance-hover-color";

let opened: Element | null = null;
let hovered: Element | null = null;

const nodeElement = (doc: Document, path: string) =>
  doc.querySelector(`[jahiatype="module"][path="${CSS.escape(path)}"]`);

/** The box of the element is open with its header, as after a click. */
const isOpen = (element: Element) =>
  element.id !== "" &&
  element.ownerDocument.querySelector(
    `#jahia-portal-root header[jahiatype="header"][data-jahia-id="${CSS.escape(element.id)}"][data-clicked="true"]`,
  ) !== null;

/** Opens the box of the node of a path, as a click on its element: true when Page Builder opened it. */
export async function openBox(doc: Document, path: string): Promise<boolean> {
  const element = nodeElement(doc, path);
  const view = doc.defaultView;
  // Page Builder opens no box for a click in a link, a button or a selection.
  if (!element || !view || element.closest("a, button") || doc.getSelection()?.type === "Range") {
    return false;
  }
  // A click on the open box closes it.
  if (!isOpen(element)) {
    // A click that bubbles follows a link around the element, and opens the box of a parent when the node has none.
    element.dispatchEvent(
      new view.MouseEvent("click", { detail: 1, bubbles: false, cancelable: true }),
    );
  }
  const end = Date.now() + WAIT;
  while (!isOpen(element)) {
    if (Date.now() > end) {
      return false;
    }
    await new Promise((resolve) => setTimeout(resolve, 16));
  }
  opened = element;
  return true;
}

/** Closes the box that openBox opened, if it is still open: Escape also clears the selection of jContent. */
export function closeOpenedBox(): void {
  const element = opened;
  opened = null;
  const view = element?.ownerDocument.defaultView;
  if (element && view && isOpen(element)) {
    element.ownerDocument.dispatchEvent(
      new view.KeyboardEvent("keydown", { key: "Escape", bubbles: true, cancelable: true }),
    );
  }
}

/** Hovers the box of the node of a path: Page Builder draws its dashed outline, here in the color given. */
export function hoverBox(doc: Document, path: string, color: string): void {
  unhoverBox();
  const element = nodeElement(doc, path);
  const view = doc.defaultView;
  if (element && view) {
    // Page Builder sets the color of a box inline on its inner div: an important rule recolors the outline.
    const style = doc.createElement("style");
    style.id = HOVER_COLOR;
    style.textContent = `[data-sel-role="page-builder-box"][data-jahia-path="${CSS.escape(path)}"][data-box-hovered="true"]:not([data-box-clicked="true"], [data-box-selected="true"]) > div { outline-color: ${color} !important; }`;
    doc.head.append(style);
    element.dispatchEvent(new view.MouseEvent("mouseenter"));
    hovered = element;
  }
}

export function unhoverBox(): void {
  const element = hovered;
  hovered = null;
  element?.ownerDocument.getElementById(HOVER_COLOR)?.remove();
  const view = element?.ownerDocument.defaultView;
  if (element && view) {
    // A leave with no relatedTarget clears nothing.
    element.dispatchEvent(
      new view.MouseEvent("mouseleave", { relatedTarget: element.ownerDocument.body }),
    );
  }
}
