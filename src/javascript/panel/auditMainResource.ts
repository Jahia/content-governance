import type { Client } from "../issues/loadIssues.ts";
import { present } from "../issues/model.ts";
import {
  AUDIT_PAGE_MUTATION,
  AUDIT_STATE_QUERY,
  nodesByPathQuery,
  SUBMIT_FOREIGN_ISSUES_MUTATION,
} from "./panel.gql.ts";
import { editFrameUrl } from "./editFrame.ts";
import { runForeignGroups } from "./runForeignGroups.ts";

const POLL_INTERVAL = 2000;

export type AuditEnd = {
  state: "STORED" | "LOST";
  foreignError?: string;
  /** The groups that could not run, on the server or in the browser: they keep their previous issues. */
  failedGroupUuids: string[];
};

export type AuditPhase =
  | { step: "starting" }
  | { step: "foreign"; groups: number }
  | {
      step: "storing";
    };

const contextPath = window.contextJsParameters?.contextPath ?? "";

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
  const groups = foreignAudit.groups.flatMap((group) => (group ? [group] : []));
  let foreignError: string | undefined;
  let failedGroupUuids: string[] = [];
  if (groups.length > 0) {
    onPhase({ step: "foreign", groups: groups.length });
    const url = `${contextPath}/cms/render/default/${language}${path}.html`;
    const outcome = await runForeignGroups(
      url,
      groups,
      foreignAudit.mainResourceUuid,
      language,
      { editFrameUrl: editFrameUrl(path, language), uuids: (paths) => nodeUuids(client, paths) },
      signal,
    );
    failedGroupUuids = outcome.failedGroupUuids;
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
  signal.throwIfAborted();
  const watch = client.watchQuery({
    query: AUDIT_STATE_QUERY,
    variables: { path, language, auditId: audit.auditId },
    fetchPolicy: "network-only",
    pollInterval: POLL_INTERVAL,
  });
  let subscription: { unsubscribe: () => void } | undefined;
  try {
    const { state, stored } = await new Promise<{
      state: AuditEnd["state"];
      stored: string[];
    }>((resolve, reject) => {
      signal.addEventListener("abort", () => reject(signal.reason), { once: true });
      subscription = watch.subscribe({
        next: ({ data: row }) => {
          const mainResource = row?.contentGovernance.mainResource;
          const state = mainResource?.auditState;
          if (mainResource && state && state !== "RUNNING") {
            const stored = mainResource.audits.flatMap((stamp) =>
              stamp?.auditId === audit.auditId ? present(stamp.failedGroupUuids) : [],
            );
            resolve({ state, stored });
          }
        },
        error: reject,
      });
    });
    return {
      state,
      foreignError,
      failedGroupUuids: [...new Set([...failedGroupUuids, ...stored])],
    };
  } finally {
    subscription?.unsubscribe();
  }
}
