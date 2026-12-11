import type { AuditState } from "./auditState.ts";
import { MAIN_RESOURCES_QUERY, SITE_QUERY } from "./issues.gql.ts";
import { type Client, type Labels, loadLabels } from "./labels.ts";
import {
  type DomainCounts,
  type Issue,
  present,
  type Rule,
  type Stamps,
  toCounts,
  toIssues,
  toRules,
  toStamps,
} from "./model.ts";

export type { Client };

export type Row = { uuid: string; path: string; stamps: Stamps; issues: Issue[] };

export type SiteIssues = {
  title: string;
  rules: Rule[];
  site: Row;
  labels: Labels;
};

export async function loadIssues(
  client: Client | undefined,
  siteKey: string,
  language: string,
  interfaceLanguage: string,
): Promise<SiteIssues> {
  if (!client) {
    throw new Error("The Apollo client of Jahia is missing");
  }
  const { data } = await client.query({
    query: SITE_QUERY,
    variables: { siteKey, language, interfaceLanguage, sitePath: `/sites/${siteKey}` },
    fetchPolicy: "network-only",
  });
  const rules = toRules(data.contentGovernance.rules);
  const { site: siteRow } = data.contentGovernance;
  const site: Row = {
    uuid: siteRow.uuid,
    path: siteRow.path,
    stamps: toStamps(siteRow),
    issues: toIssues(siteRow.path, siteRow.issues),
  };
  const labels = await loadLabels(client, rules, [], language, interfaceLanguage);
  const title = data.jcr.nodeByPath?.displayName ?? siteKey;
  return { title, rules, site, labels };
}

export type TableRow = {
  uuid: string;
  path: string;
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

export async function loadMainResources(
  client: Client,
  siteKey: string,
  language: string,
  page: { pathContains: string; offset: number; limit: number },
): Promise<MainResourcePage> {
  const { data } = await client.query({
    query: MAIN_RESOURCES_QUERY,
    variables: { siteKey, language, ...page },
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
      stamps: toStamps(row),
      state: row.state ?? undefined,
      counts: toCounts(row.counts),
    })),
  };
}
