import { Button, Header, LayoutContent, Loader, Typography } from "@jahia/moonstone";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { auditMainResource } from "../panel/auditMainResource.ts";
import { AuditSummary, Notice, type NoticeProps } from "./AuditSummary.tsx";
import { latestStamps } from "./auditState.ts";
import { defaultTab, domainTabs, sections, tabKeyOf, tabKeys } from "./domains.ts";
import { countSeverities, groupByRule } from "./groupIssues.ts";
import { DomainTabs, RuleGroups, Sections, SeverityCounts, ViewSwitch } from "./IssueList.tsx";
import styles from "./IssuesApp.module.css";
import { ruleLabel } from "./labels.ts";
import { loadIssues, type Row, rulesChangedAt, type SiteIssues } from "./loadIssues.ts";
import { jcontentUrl, MainResourceTable } from "./MainResourceTable.tsx";
import { AUDIT_SITE_MUTATION } from "./issues.gql.ts";
import type { Issue } from "./model.ts";
import { useStoredView } from "./useStoredView.ts";

type Props = { siteKey: string; language: string };

type Result = { request: string; error?: string; data?: SiteIssues };

export default function IssuesApp({ siteKey, language }: Props) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const interfaceLanguage = i18n.language;
  const client = globalThis.jahia?.apolloClient;
  const [reads, setReads] = useState(0);
  const request = `${siteKey}/${language}/${interfaceLanguage}/${reads}`;
  const [result, setResult] = useState<Result>();
  const [view, setView] = useStoredView();
  const [tabKey, setTabKey] = useState<string>();
  const [auditing, setAuditing] = useState<string>();
  const [notice, setNotice] = useState<NoticeProps>();
  const stop = useRef<AbortController | null>(null);
  const reload = useCallback(() => setReads((count) => count + 1), []);

  useEffect(() => {
    const done = (outcome: Omit<Result, "request">) => setResult({ request, ...outcome });
    loadIssues(client, siteKey, language, interfaceLanguage).then(
      (data) => done({ data }),
      (error: Error) => done({ error: error.message }),
    );
  }, [request, client, siteKey, language, interfaceLanguage]);

  useEffect(() => () => stop.current?.abort(), []);

  const state = result?.request === request ? result : undefined;
  const data = state?.data ?? result?.data;
  const ruleUuids = useMemo(() => data?.rules.map((rule) => rule.uuid) ?? [], [data]);
  const tabs = useMemo(
    () =>
      data
        ? domainTabs(data.rules, [...data.site.issues, ...data.rows.flatMap((r) => r.issues)])
        : [],
    [data],
  );
  const tab = tabs.find((candidate) => candidate.key === tabKey) ?? defaultTab(tabs);
  const inTab = useMemo(() => {
    const keys = tabKeys(data?.rules ?? []);
    return (issue: Issue) => tabKeyOf(keys, issue) === tab?.key;
  }, [data, tab?.key]);
  const rows = useMemo(
    () => (data?.rows ?? []).map((row) => ({ ...row, issues: row.issues.filter(inTab) })),
    [data, inTab],
  );
  const allIssues = useMemo(() => rows.flatMap((row) => row.issues), [rows]);
  const byRule = useMemo(
    () => (view === "rule" && data ? sections(data.rules, groupByRule(ruleUuids, allIssues)) : []),
    [view, data, ruleUuids, allIssues],
  );
  const siteGroups = useMemo(
    () => (data ? groupByRule(ruleUuids, data.site.issues.filter(inTab)) : []),
    [data, ruleUuids, inTab],
  );
  const hasSiteRules = data?.rules.some((rule) => rule.scope === "SITE") ?? false;
  const tabHasSiteRules = tab?.rules.some((rule) => rule.scope === "SITE") ?? false;
  const audited = data?.rows.filter((row) => row.stamps.audits.length > 0).length ?? 0;

  const auditSite = () => {
    if (!client) {
      return;
    }
    setAuditing("site");
    setNotice(undefined);
    client
      .mutate({ mutation: AUDIT_SITE_MUTATION, variables: { siteKey, language } })
      .then(({ data: audit }) => {
        const failed = (audit?.contentGovernance.auditSite.failedRuleUuids ?? [])
          .flatMap((uuid) => (uuid && data ? [ruleLabel(data.labels, uuid)] : []))
          .join(", ");
        if (failed) {
          setNotice({ variant: "warning", text: t("panel.failedRules", { rules: failed }) });
        }
      })
      .catch((error: Error) =>
        setNotice({ variant: "danger", text: t("panel.auditError", { error: error.message }) }),
      )
      .finally(() => {
        setAuditing(undefined);
        reload();
      });
  };

  const auditRow = (row: Row) => {
    if (!client) {
      return;
    }
    const controller = new AbortController();
    stop.current = controller;
    setAuditing(row.uuid);
    setNotice(undefined);
    auditMainResource(client, row.path, language, controller.signal)
      .then(({ progress, foreignError }) => {
        if (foreignError) {
          setNotice({ variant: "danger", text: t("panel.foreignError", { error: foreignError }) });
        } else if (progress !== "stored") {
          setNotice({ variant: "warning", text: t("panel.lost") });
        }
      })
      .catch((error: Error) => {
        if (!controller.signal.aborted) {
          setNotice({ variant: "danger", text: t("panel.auditError", { error: error.message }) });
        }
      })
      .finally(() => {
        setAuditing(undefined);
        reload();
      });
  };

  return (
    <LayoutContent
      header={
        <Header
          title={t("issues.title", { site: data?.title ?? siteKey })}
          mainActions={
            hasSiteRules ? (
              <Button
                color="accent"
                size="big"
                label={t("issues.auditSite")}
                isLoading={auditing === "site"}
                isDisabled={auditing !== undefined}
                onClick={auditSite}
              />
            ) : undefined
          }
        />
      }
      hasPadding
    >
      <div className={styles.page}>
        {!data && !result?.error && <Loader size="big" />}
        {state?.error && (
          <Typography className={styles.error}>
            {t("issues.error", { error: state.error })}
          </Typography>
        )}
        {notice && <Notice {...notice} />}
        {data && data.rules.length === 0 && (
          <section className={styles.section}>
            <Typography>{t("issues.noRules")}</Typography>
            <a href={jcontentUrl(siteKey, language, `/sites/${siteKey}/contents/`)}>
              <Typography>{t("issues.createRule")}</Typography>
            </a>
          </section>
        )}
        {data && tabs.length > 0 && (
          <DomainTabs tabs={tabs} selected={tab?.key} onChange={setTabKey} />
        )}
        {data && tabHasSiteRules && (
          <section className={styles.section}>
            <Typography variant="title">{t("issues.siteRules")}</Typography>
            {latestStamps(data.site.stamps.audits).length === 0 ? (
              <Typography>{t("issues.siteNotAudited")}</Typography>
            ) : (
              <AuditSummary state={undefined} stamps={data.site.stamps} />
            )}
            {siteGroups.length === 0 && latestStamps(data.site.stamps.audits).length > 0 && (
              <Typography>{t("issues.siteNone")}</Typography>
            )}
            <RuleGroups groups={siteGroups} labels={data.labels} showPath={false} />
          </section>
        )}
        {data && data.rules.length > 0 && (
          <section className={styles.section}>
            <Typography variant="title">{t("issues.mainResources")}</Typography>
            <div className={styles.toolbar}>
              <div className={styles.summary}>
                <Typography>{t("issues.audited", { count: data.rows.length, audited })}</Typography>
                <SeverityCounts {...countSeverities(allIssues)} />
              </div>
              <ViewSwitch view={view} onChange={setView} />
            </div>
            {view === "content" && client && (
              <MainResourceTable
                client={client}
                siteKey={siteKey}
                language={language}
                rows={rows}
                ruleUuids={ruleUuids}
                labels={data.labels}
                rulesChanged={rulesChangedAt(data.labels, data.rules)}
                onAudit={auditRow}
                auditing={auditing}
              />
            )}
            {view === "rule" && allIssues.length === 0 && (
              <Typography>{t("domains.none")}</Typography>
            )}
            {view === "rule" && <Sections sections={byRule} labels={data.labels} showPath />}
          </section>
        )}
      </div>
    </LayoutContent>
  );
}
