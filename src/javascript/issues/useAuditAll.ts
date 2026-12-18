import { useEffect, useRef, useState } from "react";
import { auditMainResource } from "../panel/auditMainResource.ts";
import { MAIN_RESOURCE_STATES_QUERY } from "./issues.gql.ts";
import type { Client } from "./loadIssues.ts";
import { present } from "./model.ts";

// The MAX_LIMIT of the API.
const LIMIT = 1000;

type Target = { uuid: string; path: string; state?: string | null };

/** Total is undefined while the pages to audit are listed. */
export type AuditAllRun = { total?: number; done: number; current?: Target };

export type AuditAllEnd = { total: number; incomplete: string[] };

// The rows are sorted by their issues, which an audit elsewhere can change between two pages: a uuid seen twice counts once.
async function listMainResources(
  client: Client,
  siteKey: string,
  language: string,
  withState: boolean,
  signal?: AbortSignal,
): Promise<Target[]> {
  const rows = new Map<string, Target>();
  for (let offset = 0, total = 1; offset < total; offset += LIMIT) {
    signal?.throwIfAborted();
    const { data } = await client.query({
      query: MAIN_RESOURCE_STATES_QUERY,
      variables: { siteKey, language, offset, limit: LIMIT, withState },
      fetchPolicy: "network-only",
    });
    const page = data.contentGovernance.mainResources;
    total = page.total;
    for (const row of present(page.rows)) {
      rows.set(row.uuid, row);
    }
  }
  return [...rows.values()];
}

type Counts = { mainResourceCount: number; auditedCount: number };

type Options = {
  client: Client;
  siteKey: string;
  language: string;
  /** Undefined until the table has loaded. */
  counts: Counts | undefined;
  onAudited: () => void;
  onEnd: (end: AuditAllEnd) => void;
  onError: (error: Error) => void;
};

/** Audits, one at a time, the main resources of the site that are not relevant, or all of them when all are. */
export function useAuditAll({
  client,
  siteKey,
  language,
  counts,
  onAudited,
  onEnd,
  onError,
}: Options) {
  const [run, setRun] = useState<AuditAllRun>();
  const [read, setRead] = useState<{ counts: Counts; allRelevant: boolean }>();
  const stop = useRef<AbortController | null>(null);
  const running = run !== undefined;
  const allAudited = counts !== undefined && counts.auditedCount >= counts.mainResourceCount;
  const allRelevant =
    counts === undefined
      ? undefined
      : !allAudited
        ? false
        : read?.counts === counts
          ? read.allRelevant
          : undefined;

  useEffect(() => () => stop.current?.abort(), []);

  // A state costs the server a walk of its main resource: they are read only when every main resource has an audit.
  useEffect(() => {
    if (running || !counts || !allAudited) {
      return;
    }
    let live = true;
    listMainResources(client, siteKey, language, true).then(
      (rows) =>
        live && setRead({ counts, allRelevant: rows.every((row) => row.state === "RELEVANT") }),
      () => live && setRead({ counts, allRelevant: false }),
    );
    return () => {
      live = false;
    };
  }, [client, siteKey, language, counts, allAudited, running]);

  const start = async () => {
    const controller = new AbortController();
    const { signal } = controller;
    stop.current = controller;
    const reaudit = allRelevant === true;
    setRun({ done: 0 });
    try {
      const targets = (await listMainResources(client, siteKey, language, !reaudit, signal))
        .filter((row) => reaudit || row.state !== "RELEVANT")
        .sort((a, b) => a.path.localeCompare(b.path));
      const incomplete: string[] = [];
      for (const [done, target] of targets.entries()) {
        setRun({ total: targets.length, done, current: target });
        try {
          const end = await auditMainResource(client, target.path, language, signal);
          if (end.state === "LOST" || end.foreignError || end.failedGroupUuids.length > 0) {
            incomplete.push(target.path);
          }
        } catch (error) {
          if (signal.aborted) {
            throw error;
          }
          incomplete.push(target.path);
        }
        onAudited();
      }
      onEnd({ total: targets.length, incomplete });
    } catch (error) {
      if (!signal.aborted) {
        onError(error as Error);
      }
    } finally {
      setRun(undefined);
      onAudited();
    }
  };

  return { run, allRelevant, start, cancel: () => stop.current?.abort() };
}
