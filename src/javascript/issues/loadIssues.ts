import type { ApolloClient, NormalizedCacheObject } from "@apollo/client";
import { type FragmentOf, readFragment } from "gql.tada";
import type { Issue } from "./groupIssues.ts";
import { IssueFields, ROWS_QUERY, RULE_LABELS_QUERY, SITE_QUERY } from "./issues.gql.ts";

const PAGE = 1000;

export type SiteIssues = {
  ruleUuids: string[];
  ruleLabels: Map<string, string>;
  issues: Issue[];
};

export type Client = ApolloClient<NormalizedCacheObject>;

export const present = <T>(items: readonly (T | null)[]): T[] =>
  items.filter((item): item is T => item !== null);

export const toIssues = (
  path: string,
  issues: readonly (FragmentOf<typeof IssueFields> | null)[],
): Issue[] => present(issues).map((fields) => ({ ...readFragment(IssueFields, fields), path }));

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
    variables,
    fetchPolicy: "network-only",
  });
  const ruleUuids = present(data.contentGovernance.rules).map((rule) => rule.uuid);
  const issues = toIssues(data.contentGovernance.site.path, data.contentGovernance.site.issues);
  for (let offset = 0; ; offset += PAGE) {
    const rows = await client.query({
      query: ROWS_QUERY,
      variables: { ...variables, offset, limit: PAGE },
      fetchPolicy: "network-only",
    });
    const page = rows.data.contentGovernance.mainResources;
    present(page).forEach((row) => issues.push(...toIssues(row.path, row.issues)));
    if (page.length < PAGE) {
      break;
    }
  }
  return {
    ruleUuids,
    ruleLabels: await loadRuleLabels(client, ruleUuids, interfaceLanguage),
    issues,
  };
}

export async function loadRuleLabels(client: Client, uuids: string[], interfaceLanguage: string) {
  if (uuids.length === 0) {
    return new Map<string, string>();
  }
  try {
    const { data } = await client.query({
      query: RULE_LABELS_QUERY,
      variables: { uuids, interfaceLanguage },
      fetchPolicy: "network-only",
    });
    return new Map(
      present(data.jcr.nodesById).map((node) => [
        node.uuid,
        node.label?.value ?? node.english?.value ?? node.name,
      ]),
    );
  } catch {
    return new Map<string, string>();
  }
}
