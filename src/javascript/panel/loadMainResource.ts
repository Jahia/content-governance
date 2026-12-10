import {
  type Client,
  loadRuleLabels,
  present,
  type SiteIssues,
  toIssues,
} from "../issues/loadIssues.ts";
import { MAIN_RESOURCE_QUERY } from "./panel.gql.ts";

export async function loadMainResource(
  client: Client,
  siteKey: string,
  path: string,
  language: string,
  interfaceLanguage: string,
): Promise<SiteIssues> {
  const { data } = await client.query({
    query: MAIN_RESOURCE_QUERY,
    variables: { siteKey, path, language, interfaceLanguage },
    fetchPolicy: "network-only",
  });
  const ruleUuids = present(data.contentGovernance.rules).map((rule) => rule.uuid);
  const { mainResource } = data.contentGovernance;
  return {
    ruleUuids,
    ruleLabels: await loadRuleLabels(client, ruleUuids, interfaceLanguage),
    issues: toIssues(mainResource.path, mainResource.issues),
  };
}
