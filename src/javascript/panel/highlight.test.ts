import { describe, expect, it } from "vitest";
import { visible } from "./highlight.ts";

const element = (width: number, height: number, shown?: boolean) =>
  ({
    getBoundingClientRect: () => ({ width, height }),
    ...(shown === undefined ? {} : { checkVisibility: () => shown }),
  }) as unknown as Element;

describe("visible", () => {
  it("accepts an element that takes room and is shown", () => {
    expect(visible(element(120, 40, true))).toBe(true);
    expect(visible(element(120, 40))).toBe(true);
  });

  it("rejects an element with no room, such as a collapsed menu", () => {
    expect(visible(element(0, 0, true))).toBe(false);
    expect(visible(element(120, 0))).toBe(false);
  });

  it("rejects an element that a style hides", () => {
    expect(visible(element(120, 40, false))).toBe(false);
  });
});
