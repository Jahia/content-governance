import { latestDate } from "./auditState.ts";
import { LAST_CHANGES_QUERY, ROWS_QUERY, SITE_QUERY } from "./issues.gql.ts";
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

/** The latest change of the rules of main resources, as milliseconds. */
export const rulesChangedAt = (labels: Labels, rules: readonly Rule[]) =>
  latestDate(
    rules
      .filter((rule) => rule.scope === "MAIN_RESOURCE")
      .map((rule) => labels.rules.get(rule.uuid)?.lastModified),
  );

/**
 * The latest change of each main resource, its content and the rules of main resources, as
 * milliseconds: the aggregated date of Jahia stops at sub-pages and at main resources, as an audit
 * does.
 */
export async function loadLastChanges(
  client: Client,
  uuids: readonly string[],
  language: string,
  rulesChanged: number | undefined,
): Promise<Map<string, number | undefined>> {
  if (uuids.length === 0) {
    return new Map();
  }
  const read = async (batch: readonly string[]) => {
    const { data } = await client.query({
      query: LAST_CHANGES_QUERY,
      variables: { uuids: [...batch], language },
      fetchPolicy: "network-only",
    });
    return present(data.jcr.nodesById).map((node): [string, number | undefined] => {
      const changed = latestDate([node.aggregatedLastModifiedDate]);
      return [node.uuid, changed === undefined ? undefined : Math.max(changed, rulesChanged ?? 0)];
    });
  };
  try {
    return new Map(await read(uuids));
  } catch {
    // nodesById fails as a whole when one node is gone: read the others one by one.
    const entries = await Promise.all(uuids.map((uuid) => read([uuid]).catch(() => [])));
    return new Map(entries.flat());
  }
}
