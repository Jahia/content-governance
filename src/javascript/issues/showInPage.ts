import type { Issue } from "./model.ts";

export type Locators = {
  editFrameSelector?: string | null;
  selector?: string | null;
  nodePath?: string | null;
};

export type Marked = "element" | "container" | null;

const otherNode = (issue: Issue, nodePath: string | null | undefined) =>
  nodePath && nodePath !== issue.path ? nodePath : null;

export const issueLocators = (
  issue: Issue,
  nodePath: string | null | undefined,
): Locators | null => {
  const { editFrameSelector, selector } = issue.target;
  if (!editFrameSelector && !selector) {
    return null;
  }
  return { editFrameSelector, selector, nodePath: otherNode(issue, nodePath) };
};

// The line of an issue with no element shows its node: Show in By check, which has no head for it, and the hover.
export const lineLocators = (
  issue: Issue,
  nodePath: string | null | undefined,
): Locators | null => {
  const node = otherNode(issue, nodePath);
  return issueLocators(issue, nodePath) ?? (node ? { nodePath: node } : null);
};
