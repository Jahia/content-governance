import type { Client } from "../issues/loadIssues.ts";
import { type AuditProgress, auditProgress, type Half } from "./auditProgress.ts";
import {
  AUDIT_PAGE_MUTATION,
  PROGRESS_QUERY,
  SUBMIT_FOREIGN_ISSUES_MUTATION,
} from "./panel.gql.ts";
import { runForeignRules } from "./runForeignRules.ts";

const POLL_INTERVAL = 2000;

export type AuditEnd = {
  progress: AuditProgress;
  foreignError?: string;
  /** The foreign rules that could not run in the browser: they keep their previous issues. */
  failedRuleUuids: string[];
};

/** What a running audit waits for: the start, the foreign rules in the browser, or the stored issues. */
export type AuditPhase =
  | { step: "starting" }
  | { step: "foreign"; rules: number }
  | {
      step: "storing";
    };

const contextPath = window.contextJsParameters?.contextPath ?? "";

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
  const halves: Half[] = ["SERVER"];
  let foreignError: string | undefined;
  let failedRuleUuids: string[] = [];
  if (rules.length > 0) {
    onPhase({ step: "foreign", rules: rules.length });
    const url = `${contextPath}/cms/render/default/${language}${path}.html`;
    const outcome = await runForeignRules(url, rules, foreignAudit.mainResourceUuid, language);
    failedRuleUuids = outcome.failedRuleUuids;
    try {
      await client.mutate({
        mutation: SUBMIT_FOREIGN_ISSUES_MUTATION,
        variables: { auditId: audit.auditId, token: foreignAudit.token, ...outcome },
      });
      halves.push("FOREIGN");
    } catch (error) {
      foreignError = (error as Error).message;
    }
  }
  onPhase({ step: "storing" });
  for (;;) {
    signal.throwIfAborted();
    const { data: row } = await client.query({
      query: PROGRESS_QUERY,
      variables: { path, language },
      fetchPolicy: "network-only",
    });
    const progress = auditProgress(row.contentGovernance.mainResource, audit.auditId, halves);
    if (progress !== "running") {
      return { progress, foreignError, failedRuleUuids };
    }
    await new Promise((resolve) => setTimeout(resolve, POLL_INTERVAL));
  }
}
