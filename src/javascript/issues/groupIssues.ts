import type { Issue } from "./model.ts";

export type Counts = { major: number; minor: number };

export type CheckIssues = { groupUuid: string; checkId: string; severity: string; issues: Issue[] };

export type GroupIssues = Counts & { groupUuid: string; checks: CheckIssues[] };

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

const rankOf = (groupUuids: readonly string[]) => (uuid: string) => {
  const index = groupUuids.indexOf(uuid);
  return index === -1 ? groupUuids.length : index;
};

export function groupByCheckGroup(
  groupUuids: readonly string[],
  issues: readonly Issue[],
): GroupIssues[] {
  const byGroup = new Map<string, Map<string, Issue[]>>();
  for (const issue of issues) {
    const byCheck = byGroup.get(issue.groupUuid) ?? new Map<string, Issue[]>();
    byGroup.set(issue.groupUuid, byCheck);
    byCheck.set(issue.checkId, [...(byCheck.get(issue.checkId) ?? []), issue]);
  }
  const rank = rankOf(groupUuids);
  return [...byGroup.entries()]
    .map(([groupUuid, byCheck]) => {
      const checks = [...byCheck.entries()]
        .map(([checkId, checkIssues]) => ({
          groupUuid,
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
      return { groupUuid, checks, ...countSeverities(checks.flatMap((check) => check.issues)) };
    })
    .sort(
      (a, b) => Number(b.major > 0) - Number(a.major > 0) || rank(a.groupUuid) - rank(b.groupUuid),
    );
}

export function groupByContent(
  groupUuids: readonly string[],
  issues: readonly Issue[],
  pageUuid: string | null = null,
): ContentGroup[] {
  const groups = new Map<string, Issue[]>();
  for (const issue of issues) {
    const key = [issue.path, issue.target.nodeUuid ?? pageUuid ?? ""].join("|");
    groups.set(key, [...(groups.get(key) ?? []), issue]);
  }
  const rank = rankOf(groupUuids);
  return [...groups.entries()]
    .map(([key, groupIssues]) => ({
      key,
      path: groupIssues[0].path,
      nodeUuid: groupIssues[0].target.nodeUuid ?? pageUuid,
      issues: [...groupIssues].sort(
        (a, b) =>
          severityRank(a.severity) - severityRank(b.severity) ||
          rank(a.groupUuid) - rank(b.groupUuid) ||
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
