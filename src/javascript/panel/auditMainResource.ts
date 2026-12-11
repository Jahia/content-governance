import type { Client } from "../issues/loadIssues.ts";
import {
  AUDIT_PAGE_MUTATION,
  AUDIT_STATE_QUERY,
  nodesByPathQuery,
  SUBMIT_FOREIGN_ISSUES_MUTATION,
} from "./panel.gql.ts";
import { runForeignRules } from "./runForeignRules.ts";

const POLL_INTERVAL = 2000;

export type AuditEnd = {
  state: "STORED" | "LOST";
  foreignError?: string;
  /** The foreign rules that could not run in the browser: they keep their previous issues. */
  failedRuleUuids: string[];
};

export type AuditPhase =
  | { step: "starting" }
  | { step: "foreign"; rules: number }
  | {
      step: "storing";
    };

const contextPath = window.contextJsParameters?.contextPath ?? "";

/** The uuid of each path that names a node, by path. */
async function nodeUuids(client: Client, paths: readonly string[]): Promise<Map<string, string>> {
  const { data } = await client.query({
    query: nodesByPathQuery(paths.length),
    variables: Object.fromEntries(paths.map((path, index) => [`p${index}`, path])),
    fetchPolicy: "no-cache",
    // A path that names no node, such as /virtualArea/menu, nulls its own field and adds an error.
    errorPolicy: "ignore",
  });
  return new Map(
    paths.flatMap((path, index): [string, string][] => {
      const uuid = data?.jcr?.[`n${index}`]?.uuid;
      return uuid ? [[path, uuid]] : [];
    }),
  );
}

export async function auditMainResource(
  client: Client,
  path: string,
  language: string,
  signal: AbortSignal,
  onPhase: (phase: AuditPhase) => void = () => {},
): Promise<AuditEnd> {
  onPhase({ step: "starting" });
  const { data } = await client.mutate({
    mutation: AUDIT_PAGE_MUTATION,
    variables: { path, language },
  });
  const audit = data?.contentGovernance.auditPage;
  if (!audit) {
    throw new Error("auditPage returned no audit");
  }
  const { foreignAudit } = audit;
  const rules = foreignAudit.rules.flatMap((rule) => (rule ? [rule] : []));
  let foreignError: string | undefined;
  let failedRuleUuids: string[] = [];
  if (rules.length > 0) {
    onPhase({ step: "foreign", rules: rules.length });
    const url = `${contextPath}/cms/render/default/${language}${path}.html`;
    const outcome = await runForeignRules(url, rules, foreignAudit.mainResourceUuid, language, {
      editFrameUrl: `${contextPath}/cms/editframe/default/${language}${path}.html?redirect=false`,
      uuids: (paths) => nodeUuids(client, paths),
    });
    failedRuleUuids = outcome.failedRuleUuids;
    try {
      await client.mutate({
        mutation: SUBMIT_FOREIGN_ISSUES_MUTATION,
        variables: { auditId: audit.auditId, token: foreignAudit.token, ...outcome },
      });
    } catch (error) {
      foreignError = (error as Error).message;
    }
  }
  onPhase({ step: "storing" });
  for (;;) {
    signal.throwIfAborted();
    const { data: row } = await client.query({
      query: AUDIT_STATE_QUERY,
      variables: { path, language, auditId: audit.auditId },
      fetchPolicy: "network-only",
    });
    const state = row.contentGovernance.mainResource.auditState;
    if (state !== "RUNNING") {
      return { state, foreignError, failedRuleUuids };
    }
    await new Promise((resolve) => setTimeout(resolve, POLL_INTERVAL));
  }
}
