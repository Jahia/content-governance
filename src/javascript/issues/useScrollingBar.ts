import { type RefObject, useEffect, useState } from "react";

/** The sides of a bar that hide part of its content. */
export type Hidden = "start" | "end" | "both" | undefined;

// The width of the fade at a side of .domainBar: a tab shown at a side that fades clears it.
const FADE = 24;

export function reveal(bar: HTMLElement, element: Element) {
  const shown = bar.getBoundingClientRect();
  const { left, right } = element.getBoundingClientRect();
  bar.scrollLeft += Math.min(0, left - FADE - shown.left) + Math.max(0, right + FADE - shown.right);
}

function hiddenSides(bar: HTMLElement): Hidden {
  const start = bar.scrollLeft > 0;
  // A zoomed page can leave a fraction of a pixel to scroll.
  const end = bar.scrollLeft + bar.clientWidth < bar.scrollWidth - 1;
  return start && end ? "both" : start ? "start" : end ? "end" : undefined;
}

/** A bar that scrolls sideways: which sides hide content, and a vertical wheel scrolls it while it can. */
export function useScrollingBar(bar: RefObject<HTMLElement | null>): Hidden {
  const [hidden, setHidden] = useState<Hidden>();
  useEffect(() => {
    const element = bar.current;
    if (!element) {
      return;
    }
    const update = () => setHidden(hiddenSides(element));
    // At an end, the wheel scrolls the page instead.
    const wheel = (event: WheelEvent) => {
      if (Math.abs(event.deltaY) <= Math.abs(event.deltaX)) {
        return;
      }
      const room = element.scrollWidth - element.clientWidth - element.scrollLeft;
      if ((event.deltaY < 0 && element.scrollLeft > 0) || (event.deltaY > 0 && room > 1)) {
        // Firefox counts a wheel in lines, of about 16 pixels.
        element.scrollLeft +=
          event.deltaMode === WheelEvent.DOM_DELTA_LINE ? event.deltaY * 16 : event.deltaY;
        event.preventDefault();
      }
    };
    const observer = new ResizeObserver(update);
    observer.observe(element);
    if (element.firstElementChild) {
      observer.observe(element.firstElementChild);
    }
    element.addEventListener("scroll", update, { passive: true });
    element.addEventListener("wheel", wheel, { passive: false });
    return () => {
      observer.disconnect();
      element.removeEventListener("scroll", update);
      element.removeEventListener("wheel", wheel);
    };
  }, [bar]);
  return hidden;
}
