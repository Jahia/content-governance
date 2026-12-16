import { Button, Checkbox, Close, EmptyData, Loader, Typography } from "@jahia/moonstone";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { ErrorBoundary, ErrorNote } from "../ErrorBoundary.tsx";
import { NAMESPACE } from "../i18n.ts";
import { auditNotice } from "../issues/auditNotice.ts";
import { LastAudit, Notice, type NoticeProps, StateChip } from "../issues/AuditSummary.tsx";
import { checkTree, defaultTab, domainTabs, treeKeys } from "../issues/domains.ts";
import { groupByContent, inPageOrder } from "../issues/groupIssues.ts";
import {
  CheckTree,
  ContentGroups,
  contentKey,
  DomainTabs,
  type IssueActions,
  SeverityCounts,
  ViewSwitch,
} from "../issues/IssueList.tsx";
import { groupLabel } from "../issues/labels.ts";
import type { Client } from "../issues/loadIssues.ts";
import { toStamps, totalCounts } from "../issues/model.ts";
import { useExpansion } from "../issues/useExpansion.ts";
import { useStoredView } from "../issues/useStoredView.ts";
import { type AuditPhase, auditMainResource } from "./auditMainResource.ts";
import { editFrameDocument, hover, show, unhover } from "./highlight.ts";
import { loadMainResource, type MainResourceIssues } from "./loadMainResource.ts";
import styles from "./Panel.module.css";
import { RUNNING_QUERY } from "./panel.gql.ts";
import { ResizeHandle, useStoredWidth } from "./ResizeHandle.tsx";
import { useDock } from "./useDock.ts";
import { usePageOrder } from "./usePageOrder.ts";

const POLL_INTERVAL = 2000;

type Props = {
  client: Client;
  siteKey: string;
  path: string;
  language: string;
  onClose: () => void;
};

type Result = { request: string; error?: string; data?: MainResourceIssues };

export default function Panel({ client, siteKey, path, language, onClose }: Props) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const interfaceLanguage = i18n.language;
  const panel = useRef<HTMLElement>(null);
  const [width, setWidth] = useStoredWidth();
  useDock(panel, width);
  const [reads, setReads] = useState(0);
  const request = `${interfaceLanguage}/${reads}`;
  const [result, setResult] = useState<Result>();
  const [phase, setPhase] = useState<AuditPhase>();
  const [notice, setNotice] = useState<NoticeProps>();
  const [view, setView] = useStoredView();
  const [showEmpty, setShowEmpty] = useState(false);
  const [pageOrdered, setPageOrdered] = useState(false);
  const [tabKey, setTabKey] = useState<string>();
  const stop = useRef<AbortController | null>(null);
  const reload = useCallback(() => setReads((count) => count + 1), []);

  useEffect(() => {
    let live = true;
    const done = (outcome: Omit<Result, "request">) => live && setResult({ request, ...outcome });
    loadMainResource(client, siteKey, path, language, interfaceLanguage).then(
      (data) => done({ data }),
      (error: Error) => done({ error: error.message }),
    );
    return () => {
      live = false;
    };
  }, [request, client, siteKey, path, language, interfaceLanguage]);

  useEffect(() => () => stop.current?.abort(), []);

  const state = result?.request === request ? result : undefined;
  const data = state?.data ?? result?.data;
  const auditing = phase !== undefined;
  const runningElsewhere = auditing ? [] : (data?.row.stamps.running ?? []);

  useEffect(() => {
    if (runningElsewhere.length === 0) {
      return;
    }
    const subscription = client
      .watchQuery({
        query: RUNNING_QUERY,
        variables: { path, language },
        fetchPolicy: "network-only",
        pollInterval: POLL_INTERVAL,
        // An error would end the subscription, and its polling with it.
        errorPolicy: "all",
      })
      .subscribe(({ data: row }) => {
        if (row && toStamps(row.contentGovernance.mainResource).running.length === 0) {
          reload();
        }
      });
    return () => subscription.unsubscribe();
  }, [runningElsewhere.length, client, path, language, reload]);

  const audit = () => {
    const controller = new AbortController();
    stop.current = controller;
    setNotice(undefined);
    setPhase({ step: "starting" });
    auditMainResource(client, path, language, controller.signal, setPhase).then(
      (end) => {
        const label = (uuid: string) => (data ? groupLabel(data.labels, uuid) : uuid);
        setNotice(auditNotice(end, label, t, interfaceLanguage));
        setPhase(undefined);
        reload();
      },
      (error: Error) => {
        if (!controller.signal.aborted) {
          setNotice({ variant: "danger", text: t("panel.auditError", { error: error.message }) });
          setPhase(undefined);
        }
      },
    );
  };

  const actions = useMemo<IssueActions>(
    () => ({
      edit: globalThis.CE_API?.edit
        ? (uuid, target) =>
            globalThis.CE_API?.edit({
              uuid,
              site: siteKey,
              lang: target ?? language,
              isFullscreen: false,
              onClosedCallback: reload,
            })
        : undefined,
      show: async (target, severity) => {
        const doc = editFrameDocument(path, language);
        return doc ? show(doc, target, severity) : null;
      },
      hover: (target, severity) => {
        const doc = target ? editFrameDocument(path, language) : null;
        if (doc && target) {
          hover(doc, target, severity);
        } else {
          unhover();
        }
      },
    }),
    [siteKey, language, path, reload],
  );

  const groupUuids = useMemo(() => data?.groups.map((checkGroup) => checkGroup.uuid) ?? [], [data]);
  const checkGroups = useMemo(() => data?.groups ?? [], [data]);
  const tabs = useMemo(
    () => (data ? domainTabs(checkGroups, data.row.issues, data.counts) : []),
    [data, checkGroups],
  );
  const tab = tabs.find((candidate) => candidate.key === tabKey) ?? defaultTab(tabs);
  const audited = data !== undefined && data.state !== "NOT_AUDITED";
  const noIssue = audited && data.row.issues.length === 0;
  const neverAudited = data?.state === "NOT_AUDITED" && !auditing && runningElsewhere.length === 0;
  const order = usePageOrder(pageOrdered && view === "content", path, language, data);
  const rows = useMemo(() => {
    if (view === "check") {
      return tab ? { tree: checkTree(tab, { empty: showEmpty && audited }) } : undefined;
    }
    const groups = groupByContent(groupUuids, data?.row.issues ?? [], data?.row.uuid ?? null);
    return {
      content: order
        ? inPageOrder(
            groups,
            order,
            data?.row.uuid ?? null,
            (uuid) => data?.labels.nodes.get(uuid)?.path,
          )
        : groups,
    };
  }, [view, groupUuids, data, tab, showEmpty, audited, order]);
  const rowKeys = rows?.content ? rows.content.map(contentKey) : treeKeys(rows?.tree ?? []);
  const topKeys = rows?.content
    ? rows.content.map(contentKey)
    : (rows?.tree ?? []).filter((node) => node.major + node.minor > 0).map((node) => node.key);
  const expansion = useExpansion(new Set(topKeys.length === 1 ? topKeys : []));
  const allClosed = rowKeys.every((key) => !expansion.isOpen(key));
  const name = data?.labels.nodes.get(data.row.uuid)?.name;
  const auditButton = (
    <Button
      color={data?.state === "RELEVANT" ? "default" : "accent"}
      label={t(data?.state === "NOT_AUDITED" ? "panel.audit" : "panel.auditAgain")}
      isLoading={auditing}
      isDisabled={auditing}
      onClick={audit}
    />
  );

  return (
    <aside ref={panel} className={styles.panel} aria-labelledby="content-governance-panel-title">
      <ResizeHandle width={width} onResize={setWidth} />
      <div className={styles.header}>
        <div className={styles.heading}>
          <Typography id="content-governance-panel-title" variant="heading" weight="bold">
            {t("panel.title")}
          </Typography>
          <div className={styles.subline}>
            <Typography variant="caption" className={styles.path} title={path}>
              {name ? `${name} · ${path}` : path}
            </Typography>
            {data && <SeverityCounts {...totalCounts(data.counts)} />}
          </div>
        </div>
        <Button variant="ghost" icon={<Close />} aria-label={t("panel.close")} onClick={onClose} />
      </div>
      <div className={styles.body}>
        <ErrorBoundary fallback={(error) => <ErrorNote error={error} />}>
          {!neverAudited && (
            <div className={styles.toolbar}>
              <div className={styles.actions}>
                {auditButton}
                {data?.state === "OUTDATED" && <StateChip state={data.state} />}
                {data && <LastAudit stamps={data.row.stamps} />}
              </div>
              {data && data.row.issues.length > 0 && <ViewSwitch view={view} onChange={setView} />}
            </div>
          )}
          {phase && (
            <div className={styles.running} aria-live="polite">
              <Loader size="small" />
              <Typography>
                {t(`panel.phase.${phase.step}`, {
                  count: phase.step === "foreign" ? phase.groups : 0,
                })}
              </Typography>
            </div>
          )}
          {notice && <Notice {...notice} />}
          {runningElsewhere.map((running) => (
            <div key={running.auditId + running.origin} className={styles.running}>
              <Loader size="small" />
              <Typography variant="caption">
                {t("panel.runningElsewhere", {
                  user: running.user,
                  date: new Date(running.startedAt).toLocaleTimeString(interfaceLanguage),
                })}
              </Typography>
            </div>
          ))}
          {!data && !result?.error && <Loader size="big" />}
          {state?.error && (
            <Typography className={styles.error}>
              {t("issues.error", { error: state.error })}
            </Typography>
          )}
          {neverAudited && (
            <div className={styles.intro}>
              <EmptyData title={t("panel.intro.title")} message={t("panel.intro.message")} />
              {auditButton}
            </div>
          )}
          {noIssue && (view === "content" || tabs.length === 0) && (
            <EmptyData title={t("issues.noIssue")} message={t("panel.none")} />
          )}
          {audited && tabs.length > 0 && (
            <>
              <div className={styles.options}>
                {view === "check" ? (
                  <label className={styles.option}>
                    <Checkbox
                      checked={showEmpty}
                      onChange={(_, __, checked) => setShowEmpty(checked)}
                    />
                    <Typography variant="caption">{t("issues.showEmpty")}</Typography>
                  </label>
                ) : (
                  <label className={styles.option}>
                    <Checkbox
                      checked={pageOrdered}
                      onChange={(_, __, checked) => setPageOrdered(checked)}
                    />
                    <Typography variant="caption">{t("issues.pageOrder")}</Typography>
                  </label>
                )}
                {rowKeys.length > 0 && (
                  <Button
                    variant="ghost"
                    size="small"
                    label={t(allClosed ? "issues.expandAll" : "issues.collapseAll")}
                    onClick={() => expansion.setAll(rowKeys, allClosed)}
                  />
                )}
              </div>
              {view === "check" && (
                <div className={styles.tabs}>
                  <DomainTabs tabs={tabs} selected={tab?.key} onChange={setTabKey} />
                </div>
              )}
              {view === "check" && tab && tab.issues.length === 0 && !rows?.tree?.length && (
                <EmptyData
                  title={t("issues.noIssue")}
                  message={t(noIssue ? "panel.none" : "domains.none")}
                />
              )}
              <div className={styles.rows}>
                {rows?.content && (
                  <ContentGroups
                    groups={rows.content}
                    checkGroups={data.groups}
                    labels={data.labels}
                    expansion={expansion}
                    actions={actions}
                    pageUuid={data.row.uuid}
                  />
                )}
                {rows?.tree && (
                  <CheckTree
                    nodes={rows.tree}
                    labels={data.labels}
                    expansion={expansion}
                    actions={actions}
                    pageUuid={data.row.uuid}
                  />
                )}
              </div>
            </>
          )}
        </ErrorBoundary>
      </div>
    </aside>
  );
}
