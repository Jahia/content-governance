import type { Issue } from "./model.ts";

export type Counts = { major: number; minor: number };

export type CheckGroup = { ruleUuid: string; checkId: string; severity: string; issues: Issue[] };

export type RuleGroup = Counts & { ruleUuid: string; checks: CheckGroup[] };

export type ContentGroup = Counts & {
  key: string;
  path: string;
  /** Null for the rendered page of the main resource, when it has no node of its own. */
  nodeUuid: string | null;
  issues: Issue[];
};

export const severityRank = (severity: string) =>
  severity === "MAJOR" ? 0 : severity === "MINOR" ? 1 : 2;

export function countSeverities(issues: readonly Issue[]): Counts {
  let major = 0;
  let minor = 0;
  for (const issue of issues) {
    if (issue.severity === "MAJOR") {
      major++;
    } else {
      minor++;
    }
  }
  return { major, minor };
}

const bySeverity = (a: Counts, b: Counts) => b.major - a.major || b.minor - a.minor;

const rankOf = (ruleUuids: readonly string[]) => (uuid: string) => {
  const index = ruleUuids.indexOf(uuid);
  return index === -1 ? ruleUuids.length : index;
};

export function groupByRule(ruleUuids: readonly string[], issues: readonly Issue[]): RuleGroup[] {
  const byRule = new Map<string, Map<string, Issue[]>>();
  for (const issue of issues) {
    const byCheck = byRule.get(issue.ruleUuid) ?? new Map<string, Issue[]>();
    byRule.set(issue.ruleUuid, byCheck);
    byCheck.set(issue.checkId, [...(byCheck.get(issue.checkId) ?? []), issue]);
  }
  const rank = rankOf(ruleUuids);
  return [...byRule.entries()]
    .map(([ruleUuid, byCheck]) => {
      const checks = [...byCheck.entries()]
        .map(([checkId, checkIssues]) => ({
          ruleUuid,
          checkId,
          severity: checkIssues[0].severity,
          issues: checkIssues,
        }))
        .sort(
          (a, b) =>
            severityRank(a.severity) - severityRank(b.severity) ||
            b.issues.length - a.issues.length ||
            a.checkId.localeCompare(b.checkId),
        );
      return { ruleUuid, checks, ...countSeverities(checks.flatMap((check) => check.issues)) };
    })
    .sort(
      (a, b) => Number(b.major > 0) - Number(a.major > 0) || rank(a.ruleUuid) - rank(b.ruleUuid),
    );
}

export function groupByContent(
  ruleUuids: readonly string[],
  issues: readonly Issue[],
  pageUuid: string | null = null,
): ContentGroup[] {
  const groups = new Map<string, Issue[]>();
  for (const issue of issues) {
    const key = [issue.path, issue.target.nodeUuid ?? pageUuid ?? ""].join("|");
    groups.set(key, [...(groups.get(key) ?? []), issue]);
  }
  const rank = rankOf(ruleUuids);
  return [...groups.entries()]
    .map(([key, groupIssues]) => ({
      key,
      path: groupIssues[0].path,
      nodeUuid: groupIssues[0].target.nodeUuid ?? pageUuid,
      issues: [...groupIssues].sort(
        (a, b) =>
          severityRank(a.severity) - severityRank(b.severity) ||
          rank(a.ruleUuid) - rank(b.ruleUuid) ||
          a.checkId.localeCompare(b.checkId),
      ),
      ...countSeverities(groupIssues),
    }))
    .sort((a, b) => bySeverity(a, b) || a.key.localeCompare(b.key));
}

/**
 * The group of the main resource first, then the groups by the place of the path of their node in `order`.
 * A node out of `order` comes last, in the order it had.
 */
export function inPageOrder(
  groups: readonly ContentGroup[],
  order: readonly string[],
  pathOf: (nodeUuid: string) => string | undefined,
): ContentGroup[] {
  const places = new Map(order.map((path, index) => [path, index]));
  const place = ({ nodeUuid, path }: ContentGroup) => {
    const nodePath = nodeUuid ? pathOf(nodeUuid) : path;
    if (nodePath === path) {
      return -1;
    }
    return (nodePath === undefined ? undefined : places.get(nodePath)) ?? order.length;
  };
  return [...groups].sort((a, b) => place(a) - place(b));
}
