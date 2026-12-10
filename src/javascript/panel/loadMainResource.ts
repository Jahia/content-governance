import { type AuditState, auditState } from "../issues/auditState.ts";
import { type Labels, loadLabels } from "../issues/labels.ts";
import { type Client, loadLastChanges, type Row, rulesChangedAt } from "../issues/loadIssues.ts";
import { type Issue, present, type Rule, toIssues, toRules, toStamps } from "../issues/model.ts";
import { MAIN_RESOURCE_QUERY } from "./panel.gql.ts";

export type MainResourceIssues = {
  rules: Rule[];
  row: Row;
  labels: Labels;
  state: AuditState | undefined;
};

export async function loadMainResource(
  client: Client,
  siteKey: string,
  path: string,
  language: string,
  interfaceLanguage: string,
): Promise<MainResourceIssues> {
  const { data } = await client.query({
    query: MAIN_RESOURCE_QUERY,
    variables: { siteKey, path, language, interfaceLanguage },
    fetchPolicy: "network-only",
  });
  const rules = toRules(data.contentGovernance.rules);
  const { mainResource } = data.contentGovernance;
  const issues: Issue[] = present(mainResource.issues).map((fields) => ({
    ...toIssues(mainResource.path, [fields])[0],
    html: present(fields.data).find((entry) => entry.key === "html")?.value ?? undefined,
  }));
  const stamps = toStamps(mainResource);
  const labels = await loadLabels(
    client,
    rules,
    [{ nodeUuid: mainResource.uuid, property: null }, ...issues.map((issue) => issue.target)],
    language,
    interfaceLanguage,
  );
  const lastChanges = await loadLastChanges(
    client,
    [mainResource.uuid],
    language,
    rulesChangedAt(labels, rules),
  );
  return {
    rules,
    row: { uuid: mainResource.uuid, path: mainResource.path, stamps, issues },
    labels,
    state: auditState(stamps, lastChanges.get(mainResource.uuid)),
  };
}
