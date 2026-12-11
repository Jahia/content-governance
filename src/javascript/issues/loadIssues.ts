import type { AuditState } from "./auditState.ts";
import { ROWS_QUERY, SITE_QUERY, STATE_QUERY } from "./issues.gql.ts";
import { type Client, type Labels, loadLabels } from "./labels.ts";
import {
  type Issue,
  present,
  type Rule,
  type Stamps,
  toIssues,
  toRules,
  toStamps,
} from "./model.ts";

const PAGE = 1000;

export type { Client };

export type Row = { uuid: string; path: string; stamps: Stamps; issues: Issue[] };

export type SiteIssues = {
  title: string;
  rules: Rule[];
  site: Row;
  rows: Row[];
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
  const variables = { siteKey, language, interfaceLanguage };
  const { data } = await client.query({
    query: SITE_QUERY,
    variables: { ...variables, sitePath: `/sites/${siteKey}` },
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
  const rows: Row[] = [];
  for (let offset = 0; ; offset += PAGE) {
    const result = await client.query({
      query: ROWS_QUERY,
      variables: { ...variables, offset, limit: PAGE },
      fetchPolicy: "network-only",
    });
    const page = present(result.data.contentGovernance.mainResources);
    rows.push(
      ...page.map((row) => ({
        uuid: row.uuid,
        path: row.path,
        stamps: toStamps(row),
        issues: toIssues(row.path, row.issues),
      })),
    );
    if (page.length < PAGE) {
      break;
    }
  }
  const labels = await loadLabels(client, rules, [], language, interfaceLanguage);
  const title = data.jcr.nodeByPath?.displayName ?? siteKey;
  return { title, rules, site, rows, labels };
}

/** A row whose state cannot be read has none. */
export async function loadStates(
  client: Client,
  rows: readonly Pick<Row, "uuid" | "path">[],
  language: string,
): Promise<Map<string, AuditState>> {
  const entries = await Promise.all(
    rows.map(async (row): Promise<[string, AuditState][]> => {
      try {
        const { data } = await client.query({
          query: STATE_QUERY,
          variables: { path: row.path, language },
          fetchPolicy: "network-only",
        });
        const { state } = data.contentGovernance.mainResource;
        return state ? [[row.uuid, state]] : [];
      } catch {
        return [];
      }
    }),
  );
  return new Map(entries.flat());
}
