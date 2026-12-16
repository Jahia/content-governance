import type { Issue, Severity } from "./model.ts";

export type Counts = { major: number; minor: number };

export type CheckIssues = {
  groupUuid: string;
  checkId: string;
  severity: Severity;
  issues: Issue[];
};

export type GroupIssues = Counts & { groupUuid: string; checks: CheckIssues[] };

export type ContentGroup = Counts & {
  key: string;
  path: string;
  /** Null for the rendered page of the main resource, when it has no node of its own. */
  nodeUuid: string | null;
  issues: Issue[];
};

export const severityRank = (severity: Severity) => (severity === "MAJOR" ? 0 : 1);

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
        .map(([checkId, checkIssues]) => {
          const issues = [...checkIssues].sort(
            (a, b) => severityRank(a.severity) - severityRank(b.severity),
          );
          return { groupUuid, checkId, severity: issues[0].severity, issues };
        })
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

export function inPageOrder(
  groups: readonly ContentGroup[],
  order: readonly string[],
  pageUuid: string | null,
  pathOf: (nodeUuid: string) => string | undefined,
): ContentGroup[] {
  const places = new Map(order.map((path, index) => [path, index]));
  const place = ({ nodeUuid }: ContentGroup) => {
    if (nodeUuid === null || nodeUuid === pageUuid) {
      return -1;
    }
    const nodePath = pathOf(nodeUuid);
    return (nodePath === undefined ? undefined : places.get(nodePath)) ?? order.length;
  };
  return [...groups].sort((a, b) => place(a) - place(b));
}

/** The language of the issues of a content, when they all point to the same one. */
export const sharedLanguage = (issues: readonly Issue[]) => {
  const languages = new Set(issues.map((issue) => issue.target.language));
  return languages.size === 1 ? ([...languages][0] ?? null) : null;
};
