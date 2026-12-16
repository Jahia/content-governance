import type { AuditState } from "./auditState.ts";
import { MAIN_RESOURCES_QUERY, SITE_QUERY } from "./issues.gql.ts";
import { type Client, type Labels, labelledTargets, shorten, toLabels } from "./labels.ts";
import {
  type DomainCounts,
  type Issue,
  present,
  type CheckGroup,
  type Stamps,
  toCounts,
  toIssues,
  toGroups,
  toStamps,
} from "./model.ts";

export type { Client };

export type Row = { uuid: string; path: string; stamps: Stamps; issues: Issue[] };

/** A content folder that holds groups of checks; `readable` is false when it is gone or the reader cannot read it. */
export type GroupRoot = { siteKey: string; path: string; readable: boolean };

export type SiteIssues = {
  title: string;
  groups: CheckGroup[];
  /** The folder of the site, then the folder of the system site. */
  roots: GroupRoot[];
  site: Row;
  labels: Labels;
};

export type Scope = "MAIN_RESOURCE" | "SITE";

/** The groups of `scope` only. */
export async function loadIssues(
  client: Client,
  siteKey: string,
  scope: Scope,
  language: string,
  interfaceLanguage: string,
): Promise<SiteIssues> {
  const { data } = await client.query({
    query: SITE_QUERY,
    variables: { siteKey, scope, language, interfaceLanguage, sitePath: `/sites/${siteKey}` },
    fetchPolicy: "network-only",
  });
  const groups = toGroups(data.contentGovernance.groups);
  const { site: siteRow } = data.contentGovernance;
  const site: Row = {
    uuid: siteRow.uuid,
    path: siteRow.path,
    stamps: toStamps(siteRow),
    issues: toIssues(siteRow.path, siteRow.issues),
  };
  const labels = toLabels(groups, labelledTargets(siteRow.issues), interfaceLanguage);
  const title = data.jcr.nodeByPath?.displayName ?? siteKey;
  const roots = present(data.contentGovernance.groupRoots).map(
    ({ siteKey: owner, path, node }) => ({
      siteKey: owner,
      path,
      readable: node !== null,
    }),
  );
  return { title, groups, roots, site, labels };
}

export type TableRow = {
  uuid: string;
  path: string;
  /** Undefined when the node cannot be read. */
  name: string | undefined;
  stamps: Stamps;
  state: AuditState | undefined;
  counts: DomainCounts;
};

export type MainResourcePage = {
  rows: TableRow[];
  /** The rows that match the search, on every page. */
  total: number;
  mainResourceCount: number;
  auditedCount: number;
  /** Of every main resource of the site, whatever the search. */
  counts: DomainCounts;
};

/** The issues of every domain or of one, the most first; or the last audit, a main resource never audited the oldest. */
export type Sort =
  | { by: "issues"; domain: string | null }
  | { by: "lastAudit"; ascending: boolean };

export const DEFAULT_SORT: Sort = { by: "issues", domain: null };

export async function loadMainResources(
  client: Client,
  siteKey: string,
  language: string,
  { sort, ...page }: { pathContains: string; sort: Sort; offset: number; limit: number },
): Promise<MainResourcePage> {
  const { data } = await client.query({
    query: MAIN_RESOURCES_QUERY,
    variables: {
      siteKey,
      language,
      ...page,
      ...(sort.by === "lastAudit"
        ? { orderBy: "LAST_AUDIT", ascending: sort.ascending }
        : { orderBy: "ISSUES", domain: sort.domain }),
    },
    fetchPolicy: "network-only",
  });
  const { rows, counts, total, mainResourceCount, auditedCount } =
    data.contentGovernance.mainResources;
  return {
    total,
    mainResourceCount,
    auditedCount,
    counts: toCounts(counts),
    rows: present(rows).map((row) => ({
      uuid: row.uuid,
      path: row.path,
      name: row.node?.displayName ? shorten(row.node.displayName) : undefined,
      stamps: toStamps(row),
      state: row.state ?? undefined,
      counts: toCounts(row.counts),
    })),
  };
}
