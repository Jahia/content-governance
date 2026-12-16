import { type FragmentOf, type ResultOf, readFragment } from "gql.tada";
import type { Counts } from "./groupIssues.ts";
import { IssueFields, CheckGroupFields, StampFields } from "./issues.gql.ts";

export type Target = {
  nodeUuid: string | null;
  property: string | null;
  /** The language that the issue is about, such as a missing translation, when it is not the audited one. */
  language: string | null;
  selector: string | null;
  editFrameSelector?: string;
};

/** A newer server can send a severity that this bundle does not know: it counts as minor. */
export type Severity = ResultOf<typeof IssueFields>["severity"];

export type Issue = {
  groupUuid: string;
  checkId: string;
  severity: Severity;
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

/** A domain is a tab; `rank` is its position, in the order of the system site, then of the site. */
export type Domain = { name: string; rank: number | null; title: string };

export type Check = { id: string; label: string | null };

export type CheckGroup = {
  uuid: string;
  nodeType: string;
  title: string;
  /** Null for a site group. */
  domain: Domain | null;
  checks: Check[];
};

/** The audit that dates the stored issues, as the state reads it. */
export type LastAudit = { user: string; timestamp: string };

export type Running = { origin: string; auditId: string; user: string; startedAt: string };

export type Stamps = { lastAudit: LastAudit | null; running: Running[] };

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
        language: target.language ?? null,
        selector: locator("selector") ?? null,
        ...(editFrameSelector ? { editFrameSelector } : {}),
      },
    };
  });

export const toGroups = (
  groups: readonly (FragmentOf<typeof CheckGroupFields> | null)[],
): CheckGroup[] =>
  present(groups).map((fields) => {
    const { checks, ...group } = readFragment(CheckGroupFields, fields);
    return {
      ...group,
      checks: present(checks).map((check) => ({ ...check, label: check.label ?? null })),
    };
  });

export const toStamps = (row: FragmentOf<typeof StampFields>): Stamps => {
  const { lastAudit, running } = readFragment(StampFields, row);
  return { lastAudit: lastAudit ?? null, running: present(running) };
};

/** By the node name of a domain. */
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
