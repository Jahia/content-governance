import { type RefObject, useLayoutEffect } from "react";

const MIN_CONTENT = 480;

const findArea = () => document.querySelector<HTMLElement>("main .moonstone-layoutContent");

/** The widest panel that still leaves the page or the list beside it room to stay usable. */
export const maxDockedWidth = () =>
  (findArea()?.getBoundingClientRect().width ?? window.innerWidth) - MIN_CONTENT;

/**
 * Docks the panel in the content area of jContent, under its header: the page or the list beside
 * it narrows to make room, as v1 did. On a narrow screen the panel covers the content instead.
 */
export function useDock(panel: RefObject<HTMLElement | null>, width: number) {
  useLayoutEffect(() => {
    let anchor: HTMLElement | null = null;
    let frame = 0;
    const resize = new ResizeObserver(() => schedule());
    const mutation = new MutationObserver(() => schedule());

    const release = () => {
      anchor?.style.removeProperty("margin-right");
      anchor = null;
    };

    const place = () => {
      const element = panel.current;
      const area = findArea();
      if (!element) {
        return;
      }
      if (!area) {
        release();
        Object.assign(element.style, { top: "0px", bottom: "0px", right: "0px" });
        return;
      }
      const next = area.lastElementChild instanceof HTMLElement ? area.lastElementChild : area;
      if (next !== anchor) {
        release();
        anchor = next;
        mutation.disconnect();
        mutation.observe(area, { childList: true });
        resize.observe(area);
      }
      const box = area.getBoundingClientRect();
      const top = anchor.getBoundingClientRect().top;
      const docked = box.width - width >= MIN_CONTENT;
      if (docked) {
        anchor.style.setProperty("margin-right", `${width}px`, "important");
      } else {
        anchor.style.removeProperty("margin-right");
      }
      Object.assign(element.style, {
        top: `${Math.max(top, box.top)}px`,
        bottom: `${Math.max(0, window.innerHeight - box.bottom)}px`,
        right: `${Math.max(0, window.innerWidth - box.right)}px`,
        width: `${Math.min(width, box.width)}px`,
      });
    };

    function schedule() {
      cancelAnimationFrame(frame);
      frame = requestAnimationFrame(place);
    }

    place();
    window.addEventListener("resize", schedule);
    return () => {
      cancelAnimationFrame(frame);
      window.removeEventListener("resize", schedule);
      resize.disconnect();
      mutation.disconnect();
      release();
    };
  }, [panel, width]);
}
