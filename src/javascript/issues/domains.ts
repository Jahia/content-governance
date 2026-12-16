import { countSeverities, type Counts } from "./groupIssues.ts";
import type { DomainCounts, Issue, CheckGroup } from "./model.ts";

export type DomainTab = Counts & {
  /** The node name of the domain. */
  key: string;
  title: string;
  groups: CheckGroup[];
  issues: Issue[];
};

const byRank = (a: { rank: number | null }, b: { rank: number | null }) =>
  (a.rank ?? Number.MAX_SAFE_INTEGER) - (b.rank ?? Number.MAX_SAFE_INTEGER);

/** The counts of a tab are those of the API, not of `issues`. */
export function domainTabs(
  groups: readonly CheckGroup[],
  issues: readonly Issue[],
  counts: DomainCounts = new Map(),
): DomainTab[] {
  const tabs = new Map<string, { rank: number | null; tab: DomainTab }>();
  const tabOfGroup = new Map<string, DomainTab>();
  for (const group of groups) {
    if (!group.domain) {
      continue;
    }
    const { name, title, rank } = group.domain;
    const entry = tabs.get(name) ?? {
      rank,
      tab: { key: name, title, groups: [], issues: [], major: 0, minor: 0 },
    };
    tabs.set(name, entry);
    entry.tab.groups.push(group);
    tabOfGroup.set(group.uuid, entry.tab);
  }
  for (const issue of issues) {
    tabOfGroup.get(issue.groupUuid)?.issues.push(issue);
  }
  return [...tabs.values()]
    .sort(byRank)
    .map(({ tab }) => ({ ...tab, ...(counts.get(tab.key) ?? { major: 0, minor: 0 }) }));
}

export const defaultTab = (tabs: readonly DomainTab[]): DomainTab | undefined =>
  tabs.find((tab) => tab.major > 0) ?? tabs.find((tab) => tab.issues.length > 0) ?? tabs[0];

export type CheckNode = Counts & {
  /** `<group uuid>/<check id>`. */
  key: string;
  groupUuid: string;
  checkId: string;
  issues: Issue[];
};

const bucket = (node: Counts) => (node.major > 0 ? 0 : node.minor > 0 ? 1 : 2);

/** The keys of the checks that can open. */
export const treeKeys = (nodes: readonly CheckNode[]): string[] =>
  nodes.flatMap((node) => (node.issues.length > 0 ? [node.key] : []));

/** The API returns no issue of a disabled check. */
export function checkTree(tab: DomainTab, { empty }: { empty: boolean }): CheckNode[] {
  const found = new Map<string, Issue[]>();
  for (const issue of tab.issues) {
    const key = `${issue.groupUuid}/${issue.checkId}`;
    found.set(key, [...(found.get(key) ?? []), issue]);
  }
  const checks: { node: CheckNode; order: number }[] = [];
  tab.groups.forEach((group, order) => {
    for (const check of group.checks) {
      const key = `${group.uuid}/${check.id}`;
      const issues = found.get(key) ?? [];
      if (issues.length > 0 || empty) {
        checks.push({
          node: {
            key,
            groupUuid: group.uuid,
            checkId: check.id,
            issues,
            ...countSeverities(issues),
          },
          order,
        });
      }
    }
  });
  return checks
    .sort(
      (a, b) =>
        bucket(a.node) - bucket(b.node) ||
        a.order - b.order ||
        a.node.checkId.localeCompare(b.node.checkId),
    )
    .map((entry) => entry.node);
}
