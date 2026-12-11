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

// By check has no head for the node of an issue: the line of an issue with no element shows the node.
export const lineLocators = (
  issue: Issue,
  nodePath: string | null | undefined,
): Locators | null => {
  const node = otherNode(issue, nodePath);
  return issueLocators(issue, nodePath) ?? (node ? { nodePath: node } : null);
};
