import { useEffect, useRef, useState } from "react";
import { fetchPageOrder, pageOrder } from "./editFrame.ts";
import { editFrameDocument } from "./highlight.ts";

/**
 * The paths of the nodes of the page in their order: in the frame of Page Builder when it shows the main
 * resource, else in the edit frame, fetched once. Undefined until known, and while `enabled` is false.
 */
export function usePageOrder(
  enabled: boolean,
  path: string,
  language: string,
  // Page Builder renders the page again after an edit: each read of the issues reads its frame again.
  issues: unknown,
): readonly string[] | undefined {
  const fetched = useRef<Promise<string[]>>(undefined);
  const [order, setOrder] = useState<readonly string[]>();

  useEffect(() => {
    if (!enabled) {
      return;
    }
    let current = true;
    const doc = editFrameDocument(path, language);
    const read = doc
      ? Promise.resolve(pageOrder(doc))
      : (fetched.current ??= fetchPageOrder(path, language));
    read.then(
      (paths) => current && setOrder(paths),
      (error: Error) => {
        console.warn("Content governance: the order of the page could not be read", error);
        fetched.current = undefined;
        if (current) {
          setOrder([]);
        }
      },
    );
    return () => {
      current = false;
    };
  }, [enabled, path, language, issues]);

  return enabled ? order : undefined;
}
