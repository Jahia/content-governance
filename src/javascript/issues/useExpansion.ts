import { useState } from "react";

export type Expansion = {
  isOpen: (key: string) => boolean;
  toggle: (key: string) => void;
  /** Opens or closes every row of `keys`, and leaves the others as they are. */
  setAll: (keys: readonly string[], open: boolean) => void;
};

/**
 * The rows that the contributor opened or closed, until the panel closes. A row is open when it is
 * open by default, such as the only row of a tab, unless the contributor closed it.
 */
export function useExpansion(openByDefault: ReadonlySet<string>): Expansion {
  const [toggled, setToggled] = useState<ReadonlySet<string>>(new Set());
  const isOpen = (key: string) => openByDefault.has(key) !== toggled.has(key);
  return {
    isOpen,
    toggle: (key) =>
      setToggled((previous) => {
        const next = new Set(previous);
        if (!next.delete(key)) {
          next.add(key);
        }
        return next;
      }),
    setAll: (keys, open) =>
      setToggled((previous) => {
        const next = new Set(previous);
        for (const key of keys) {
          if (openByDefault.has(key) === open) {
            next.delete(key);
          } else {
            next.add(key);
          }
        }
        return next;
      }),
  };
}
