import { countSeverities, type Counts } from "./groupIssues.ts";
import type { DomainCounts, Issue, CheckGroup } from "./model.ts";

/** The key of the tab of the groups outside any domain folder. */
export const OTHER = "";

export type DomainTab = Counts & {
  /** The path of the folder of the first level, or `OTHER`. */
  key: string;
  /** Undefined for `OTHER`. */
  title: string | undefined;
  groups: CheckGroup[];
  issues: Issue[];
};

const byRank = (a: { rank: number | null }, b: { rank: number | null }) =>
  (a.rank ?? Number.MAX_SAFE_INTEGER) - (b.rank ?? Number.MAX_SAFE_INTEGER);

const tabKeys = (groups: readonly CheckGroup[]): ReadonlyMap<string, string> =>
  new Map(groups.map((group) => [group.uuid, group.domain?.levels[0]?.path ?? OTHER]));

const tabKeyOf = (keys: ReadonlyMap<string, string>, issue: Issue) =>
  keys.get(issue.groupUuid) ?? OTHER;

/** The counts of a tab are those of the API, not of `issues`. */
export function domainTabs(
  groups: readonly CheckGroup[],
  issues: readonly Issue[],
  counts: DomainCounts = new Map(),
): DomainTab[] {
  const keys = tabKeys(groups);
  const tabs = new Map<string, { rank: number | null; tab: DomainTab }>();
  const tabOf = (key: string, title: string | undefined, rank: number | null) => {
    const entry = tabs.get(key) ?? {
      rank,
      tab: { key, title, groups: [], issues: [], major: 0, minor: 0 },
    };
    tabs.set(key, entry);
    return entry.tab;
  };
  for (const group of groups) {
    const level = group.domain?.levels[0];
    tabOf(level?.path ?? OTHER, level?.title, level?.rank ?? null).groups.push(group);
  }
  for (const issue of issues) {
    tabOf(tabKeyOf(keys, issue), undefined, null).issues.push(issue);
  }
  return [...tabs.values()]
    .sort((a, b) => Number(a.tab.key === OTHER) - Number(b.tab.key === OTHER) || byRank(a, b))
    .map(({ tab }) => ({ ...tab, ...(counts.get(tab.key) ?? { major: 0, minor: 0 }) }));
}

export const defaultTab = (tabs: readonly DomainTab[]): DomainTab | undefined =>
  tabs.find((tab) => tab.major > 0) ?? tabs.find((tab) => tab.issues.length > 0) ?? tabs[0];

export type CheckNode = Counts & {
  kind: "check";
  /** `<group uuid>/<check id>`. */
  key: string;
  groupUuid: string;
  checkId: string;
  issues: Issue[];
};

export type FolderNode = Counts & {
  kind: "folder";
  key: string;
  title: string;
  children: TreeNode[];
};

export type TreeNode = FolderNode | CheckNode;

type Draft = {
  key: string;
  title: string;
  rank: number | null;
  folders: Map<string, Draft>;
  checks: { node: CheckNode; order: number }[];
};

const draft = (key: string, title: string, rank: number | null): Draft => ({
  key,
  title,
  rank,
  folders: new Map(),
  checks: [],
});

const bucket = (node: Counts) => (node.major > 0 ? 0 : node.minor > 0 ? 1 : 2);

const finish = (folder: Draft): TreeNode[] => {
  const folders = [...folder.folders.values()].sort(byRank).flatMap((child): FolderNode[] => {
    const children = finish(child);
    return children.length === 0
      ? []
      : [
          {
            kind: "folder",
            key: child.key,
            title: child.title,
            children,
            major: children.reduce((sum, node) => sum + node.major, 0),
            minor: children.reduce((sum, node) => sum + node.minor, 0),
          },
        ];
  });
  const checks = folder.checks
    .sort(
      (a, b) =>
        bucket(a.node) - bucket(b.node) ||
        a.order - b.order ||
        a.node.checkId.localeCompare(b.node.checkId),
    )
    .map((entry) => entry.node);
  return [...folders, ...checks];
};

/** The keys of the rows that open and close; with `isOpen`, of those that show: none under a closed folder. */
export const treeKeys = (
  nodes: readonly TreeNode[],
  isOpen: (key: string) => boolean = () => true,
): string[] =>
  nodes.flatMap((node) =>
    node.kind === "folder"
      ? [node.key, ...(isOpen(node.key) ? treeKeys(node.children, isOpen) : [])]
      : node.issues.length > 0
        ? [node.key]
        : [],
  );

/** The API returns no issue of a disabled check. */
export function checkTree(tab: DomainTab, { empty }: { empty: boolean }): TreeNode[] {
  const found = new Map<string, Issue[]>();
  for (const issue of tab.issues) {
    const key = `${issue.groupUuid}/${issue.checkId}`;
    found.set(key, [...(found.get(key) ?? []), issue]);
  }
  const root = draft("", "", null);
  const folderOf = (group: CheckGroup) => {
    let folder = root;
    for (const level of group.domain?.levels.slice(1) ?? []) {
      const next = folder.folders.get(level.path) ?? draft(level.path, level.title, level.rank);
      folder.folders.set(level.path, next);
      folder = next;
    }
    return folder;
  };
  tab.groups.forEach((group, order) => {
    for (const check of group.checks) {
      const key = `${group.uuid}/${check.id}`;
      const issues = found.get(key) ?? [];
      if (issues.length > 0 || empty) {
        folderOf(group).checks.push({
          node: {
            kind: "check",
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
  return finish(root);
}
