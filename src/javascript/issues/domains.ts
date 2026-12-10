import { countSeverities, type Counts, type RuleGroup } from "./groupIssues.ts";
import type { Issue, Rule } from "./model.ts";

/** The key of the tab of the rules outside any domain folder. */
export const OTHER = "";

export type DomainTab = Counts & {
  /** The path of the folder of the first level, or `OTHER`. */
  key: string;
  /** The title of the folder; undefined for `OTHER`. */
  title: string | undefined;
  rules: Rule[];
  issues: Issue[];
};

export type Section =
  | (Counts & { kind: "folder"; key: string; title: string; rules: RuleGroup[] })
  | { kind: "rule"; key: string; rule: RuleGroup };

const byRank = (a: { rank: number | null }, b: { rank: number | null }) =>
  (a.rank ?? Number.MAX_SAFE_INTEGER) - (b.rank ?? Number.MAX_SAFE_INTEGER);

/** The tab of each rule: the path of its folder of the first level, or `OTHER`. */
export const tabKeys = (rules: readonly Rule[]): ReadonlyMap<string, string> =>
  new Map(rules.map((rule) => [rule.uuid, rule.domain?.levels[0]?.path ?? OTHER]));

export const tabKeyOf = (keys: ReadonlyMap<string, string>, issue: Issue) =>
  keys.get(issue.ruleUuid) ?? OTHER;

/**
 * One tab for each folder of the first level that holds a rule of the site, in the order of the
 * folders, with its counts; the rules outside any domain folder come last, under `OTHER`.
 */
export function domainTabs(rules: readonly Rule[], issues: readonly Issue[]): DomainTab[] {
  const keys = tabKeys(rules);
  const tabs = new Map<string, { rank: number | null; tab: DomainTab }>();
  const tabOf = (key: string, title: string | undefined, rank: number | null) => {
    const entry = tabs.get(key) ?? {
      rank,
      tab: { key, title, rules: [], issues: [], major: 0, minor: 0 },
    };
    tabs.set(key, entry);
    return entry.tab;
  };
  for (const rule of rules) {
    const level = rule.domain?.levels[0];
    tabOf(level?.path ?? OTHER, level?.title, level?.rank ?? null).rules.push(rule);
  }
  for (const issue of issues) {
    tabOf(tabKeyOf(keys, issue), undefined, null).issues.push(issue);
  }
  return [...tabs.values()]
    .sort((a, b) => Number(a.tab.key === OTHER) - Number(b.tab.key === OTHER) || byRank(a, b))
    .map(({ tab }) => ({ ...tab, ...countSeverities(tab.issues) }));
}

/** The tab to open first: the first with a major issue, else the first with an issue. */
export const defaultTab = (tabs: readonly DomainTab[]): DomainTab | undefined =>
  tabs.find((tab) => tab.major > 0) ?? tabs.find((tab) => tab.issues.length > 0) ?? tabs[0];

/** A check of a rule, with the issues it found; it takes its folder and its order from its rule. */
export type CheckNode = Counts & {
  kind: "check";
  /** `<rule uuid>/<check id>`. */
  key: string;
  ruleUuid: string;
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

/**
 * The folders under the folder of a tab, at any depth, in the order of the folders, then the checks
 * right in each folder: those with major issues, then minor ones, then, with `empty`, the checks that
 * found nothing, each kept in the order of its rule. An issue of a check that its rule no longer
 * enables still shows, in the folder of its rule.
 */
export function checkTree(tab: DomainTab, { empty }: { empty: boolean }): TreeNode[] {
  const found = new Map<string, Issue[]>();
  for (const issue of tab.issues) {
    const key = `${issue.ruleUuid}/${issue.checkId}`;
    found.set(key, [...(found.get(key) ?? []), issue]);
  }
  const root = draft("", "", null);
  const folderOf = (rule: Rule | undefined) => {
    let folder = root;
    for (const level of rule?.domain?.levels.slice(1) ?? []) {
      const next = folder.folders.get(level.path) ?? draft(level.path, level.title, level.rank);
      folder.folders.set(level.path, next);
      folder = next;
    }
    return folder;
  };
  const add = (ruleUuid: string, checkId: string, order: number, issues: Issue[]) => {
    const rule = tab.rules[order];
    folderOf(rule).checks.push({
      node: {
        kind: "check",
        key: `${ruleUuid}/${checkId}`,
        ruleUuid,
        checkId,
        issues,
        ...countSeverities(issues),
      },
      order: rule ? order : Number.MAX_SAFE_INTEGER,
    });
  };
  tab.rules.forEach((rule, order) => {
    for (const check of rule.checks) {
      const issues = found.get(`${rule.uuid}/${check.id}`) ?? [];
      found.delete(`${rule.uuid}/${check.id}`);
      if (issues.length > 0 || empty) {
        add(rule.uuid, check.id, order, issues);
      }
    }
  });
  for (const issues of found.values()) {
    const { ruleUuid, checkId } = issues[0];
    add(
      ruleUuid,
      checkId,
      tab.rules.findIndex((rule) => rule.uuid === ruleUuid),
      issues,
    );
  }
  return finish(root);
}

/** Compares two paths of ranks: the order of the folders, a folder before its sub-folders. */
const byRanks = (a: readonly (number | null)[], b: readonly (number | null)[]) => {
  for (let i = 0; i < Math.min(a.length, b.length); i++) {
    const order = byRank({ rank: a[i] }, { rank: b[i] });
    if (order !== 0) {
      return order;
    }
  }
  return a.length - b.length;
};

/**
 * The sections of a tab: one for each folder under the folder of the tab, at any depth, titled with
 * the titles of its path, in the order of the folders; then one for each rule right in the folder of
 * the tab. The rule groups keep their order.
 */
export function sections(rules: readonly Rule[], groups: readonly RuleGroup[]): Section[] {
  const domains = new Map(rules.map((rule) => [rule.uuid, rule.domain]));
  const folders = new Map<
    string,
    { key: string; title: string; ranks: (number | null)[]; rules: RuleGroup[] }
  >();
  const direct: Section[] = [];
  for (const group of groups) {
    const levels = domains.get(group.ruleUuid)?.levels.slice(1) ?? [];
    const last = levels.at(-1);
    if (last) {
      const folder = folders.get(last.path) ?? {
        key: last.path,
        title: levels.map((level) => level.title).join(" › "),
        ranks: levels.map((level) => level.rank),
        rules: [],
      };
      folders.set(last.path, folder);
      folder.rules.push(group);
    } else {
      direct.push({ kind: "rule", key: group.ruleUuid, rule: group });
    }
  }
  const nested: Section[] = [...folders.values()]
    .sort((a, b) => byRanks(a.ranks, b.ranks))
    .map((folder) => ({
      kind: "folder",
      key: folder.key,
      title: folder.title,
      rules: folder.rules,
      major: folder.rules.reduce((sum, rule) => sum + rule.major, 0),
      minor: folder.rules.reduce((sum, rule) => sum + rule.minor, 0),
    }));
  return [...nested, ...direct];
}
