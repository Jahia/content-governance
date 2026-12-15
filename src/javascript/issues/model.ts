import { type FragmentOf, readFragment } from "gql.tada";
import type { Counts } from "./groupIssues.ts";
import { IssueFields, CheckGroupFields, StampFields } from "./issues.gql.ts";

export type Target = {
  nodeUuid: string | null;
  property: string | null;
  selector: string | null;
  editFrameSelector?: string;
};

export type Issue = {
  groupUuid: string;
  checkId: string;
  severity: string;
  groupFailed: boolean;
  message: string;
  target: Target;
  /** The main resource of the issue, or the site for a site group. */
  path: string;
  /** The markup of the element of the issue, when a foreign group found it in the rendered page. */
  html?: string;
  /** The markup of the element that the check compared it with, such as the heading before it. */
  previous?: string;
};

/** `rank` is its position among the folders of its parent. */
export type DomainLevel = { name: string; path: string; rank: number | null; title: string };

/** The folders from `contents/content-governance` to a group: the first level is a tab, the second a section. */
export type Domain = { path: string; levels: DomainLevel[] };

/** An enabled check of a group; `label` comes from its inspector, null when none is known. */
export type Check = { id: string; severity: string; label: string | null };

export type CheckGroup = {
  uuid: string;
  nodeType: string;
  scope: string;
  title: string;
  domain: Domain | null;
  checks: Check[];
};

export type Stamp = { origin: string; auditId: string; user: string; timestamp: string };

export type Running = { origin: string; auditId: string; user: string; startedAt: string };

export type Stamps = { audits: Stamp[]; running: Running[] };

export const present = <T>(items: readonly (T | null | undefined)[]): T[] =>
  items.filter((item): item is T => item !== null && item !== undefined);

export const toIssues = (
  path: string,
  issues: readonly (FragmentOf<typeof IssueFields> | null)[],
): Issue[] =>
  present(issues).map((fields) => {
    const { target, ...issue } = readFragment(IssueFields, fields);
    const locator = (key: string) =>
      present(target.locator).find((entry) => entry.key === key)?.value ?? undefined;
    const editFrameSelector = locator("editFrameSelector");
    return {
      ...issue,
      path,
      target: {
        nodeUuid: target.nodeUuid ?? null,
        property: target.property ?? null,
        selector: locator("selector") ?? null,
        ...(editFrameSelector ? { editFrameSelector } : {}),
      },
    };
  });

export const toGroups = (
  groups: readonly (FragmentOf<typeof CheckGroupFields> | null)[],
): CheckGroup[] =>
  present(groups).map((fields) => {
    const { domain, checks, ...group } = readFragment(CheckGroupFields, fields);
    return {
      ...group,
      domain: domain ? { path: domain.path, levels: present(domain.levels) } : null,
      checks: present(checks).map((check) => ({ ...check, label: check.label ?? null })),
    };
  });

export const toStamps = (row: FragmentOf<typeof StampFields>): Stamps => {
  const { audits, running } = readFragment(StampFields, row);
  return { audits: present(audits), running: present(running) };
};

/** By the path of a domain of the first level, `OTHER` for the groups outside any domain. */
export type DomainCounts = ReadonlyMap<string, Counts>;

export const toCounts = (
  counts: readonly ({ domain: string; major: number; minor: number } | null)[],
): DomainCounts =>
  new Map(present(counts).map(({ domain, major, minor }) => [domain, { major, minor }]));

export const totalCounts = (counts: DomainCounts): Counts =>
  [...counts.values()].reduce(
    (sum, { major, minor }) => ({ major: sum.major + major, minor: sum.minor + minor }),
    { major: 0, minor: 0 },
  );
