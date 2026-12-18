import { type ComponentProps, createElement } from "react";
import { createRoot } from "react-dom/client";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ErrorBoundary, ErrorNote } from "./ErrorBoundary.tsx";

afterEach(() => {
  document.body.replaceChildren();
  vi.restoreAllMocks();
});

function Broken(): never {
  throw new Error("STATES[state] is undefined");
}

describe("ErrorBoundary", () => {
  it("shows the error of a view in place of the view, and logs it", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    const host = document.body.appendChild(document.createElement("div"));
    createRoot(host).render(
      createElement(
        ErrorBoundary,
        {
          fallback: (error: Error) => createElement(ErrorNote, { error }),
        } as ComponentProps<typeof ErrorBoundary>,
        createElement(Broken),
      ),
    );

    await expect.poll(() => host.querySelector('[role="alert"]')).not.toBeNull();
    expect(console.error).toHaveBeenCalledWith(
      "Content governance: a view failed",
      expect.any(Error),
    );
  });

  it("shows nothing without a fallback", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    const host = document.body.appendChild(document.createElement("div"));
    createRoot(host).render(
      createElement(
        ErrorBoundary,
        {} as ComponentProps<typeof ErrorBoundary>,
        createElement(Broken),
      ),
    );

    await expect.poll(() => vi.mocked(console.error).mock.calls.length).toBeGreaterThan(0);
    expect(host.innerHTML).toBe("");
  });
});
