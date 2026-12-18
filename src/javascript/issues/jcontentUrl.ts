import { registry } from "@jahia/ui-extender";

/** The part of an accordion item of jContent that its URLs read. */
type AccordionItem = {
  key: string;
  isEnabled?: (siteKey: string) => boolean;
  canDisplayItem?: (params: { folderNode: { path: string } }) => boolean;
  getUrlPathPart?: (siteKey: string, path: string, item: AccordionItem) => string;
};

/**
 * The URL that opens `path` of the site `siteKey` in jContent, built as jContent builds it: in the first accordion
 * that displays the path. Undefined when no accordion displays it.
 */
export function jcontentUrl(siteKey: string, language: string, path: string): string | undefined {
  const items = registry.find({
    type: "accordionItem",
    target: "jcontent",
  }) as unknown as AccordionItem[];
  const item = items.find(
    (accordion) =>
      (accordion.isEnabled?.(siteKey) ?? true) &&
      accordion.canDisplayItem?.({ folderNode: { path } }),
  );
  if (!item) {
    return undefined;
  }
  const part = item.getUrlPathPart ? item.getUrlPathPart(siteKey, path, item) : path;
  const encoded = part.replaceAll(/[^/]/g, encodeURIComponent);
  const contextPath = window.contextJsParameters?.contextPath ?? "";
  return `${contextPath}/jahia/jcontent/${siteKey}/${language}/${item.key}${encoded}`;
}
