import { useApolloClient } from "@apollo/client";
import { Header, LayoutContent, Loader, Paper, Typography } from "@jahia/moonstone";
import { type ReactNode, useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { Notice, type NoticeProps } from "./AuditSummary.tsx";
import { type Client, loadIssues, type Scope, type SiteIssues } from "./loadIssues.ts";
import styles from "./SitePage.module.css";

type Result = { request: string; error?: string; data?: SiteIssues };

type Audit = (client: Client, signal: AbortSignal) => Promise<NoticeProps | undefined>;

export function useSiteIssues(siteKey: string, language: string, scope: Scope) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const interfaceLanguage = i18n.language;
  const client = useApolloClient();
  const [reads, setReads] = useState(0);
  const request = `${siteKey}/${language}/${interfaceLanguage}/${reads}`;
  const [result, setResult] = useState<Result>();
  const [auditing, setAuditing] = useState<string>();
  const [notice, setNotice] = useState<NoticeProps>();
  const stop = useRef<AbortController | null>(null);

  useEffect(() => {
    let live = true;
    const done = (outcome: Omit<Result, "request">) => live && setResult({ request, ...outcome });
    loadIssues(client, siteKey, scope, language, interfaceLanguage).then(
      (data) => done({ data }),
      (error: Error) => done({ error: error.message }),
    );
    return () => {
      live = false;
    };
  }, [request, client, siteKey, scope, language, interfaceLanguage]);

  useEffect(() => () => stop.current?.abort(), []);

  const audit = (key: string, run: Audit) => {
    const controller = new AbortController();
    stop.current = controller;
    setAuditing(key);
    setNotice(undefined);
    run(client, controller.signal)
      .then(setNotice, (error: Error) => {
        if (!controller.signal.aborted) {
          setNotice({ variant: "danger", text: t("panel.auditError", { error: error.message }) });
        }
      })
      .finally(() => {
        setAuditing(undefined);
        setReads((count) => count + 1);
      });
  };

  return {
    client,
    reads,
    data: result?.data,
    error: result?.request === request ? result.error : undefined,
    loading: !result?.data && !result?.error,
    notice,
    setNotice,
    auditing,
    audit,
    refresh: () => setReads((count) => count + 1),
  };
}

type Props = {
  title: string;
  actions?: ReactNode;
  issues: ReturnType<typeof useSiteIssues>;
  children: (data: SiteIssues) => ReactNode;
};

export function SitePage({ title, actions, issues, children }: Props) {
  const { t } = useTranslation(NAMESPACE);
  return (
    <LayoutContent header={<Header title={title} mainActions={actions} />} hasPadding>
      <div className={styles.page}>
        {issues.loading && <Loader size="big" />}
        {issues.error && (
          <Typography className={styles.error}>
            {t("issues.error", { error: issues.error })}
          </Typography>
        )}
        {issues.notice && <Notice {...issues.notice} />}
        {issues.data && (
          <Paper hasPadding className={styles.paper}>
            {children(issues.data)}
          </Paper>
        )}
      </div>
    </LayoutContent>
  );
}
