import { useState } from "react";
import type { View } from "./IssueList.tsx";

const KEY = "content-governance.view";

const read = (fallback: View): View => {
  try {
    const value = globalThis.localStorage?.getItem(KEY);
    return value === "content" || value === "check" ? value : fallback;
  } catch {
    return fallback;
  }
};

/** The grouping that the contributor chose last, by content by default, kept in the browser. */
export function useStoredView(fallback: View = "content"): [View, (view: View) => void] {
  const [view, setView] = useState(() => read(fallback));
  return [
    view,
    (next) => {
      setView(next);
      try {
        globalThis.localStorage?.setItem(KEY, next);
      } catch {
        // A browser that refuses storage keeps the choice until the panel closes.
      }
    },
  ];
}
