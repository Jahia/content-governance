import { Header, LayoutContent, Loader, Typography } from "@jahia/moonstone";
import { type ReactNode, useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { Notice, type NoticeProps } from "./AuditSummary.tsx";
import { type Client, loadIssues, type SiteIssues } from "./loadIssues.ts";
import styles from "./SitePage.module.css";

type Result = { request: string; error?: string; data?: SiteIssues };

type Audit = (client: Client, signal: AbortSignal) => Promise<NoticeProps | undefined>;

/** The issues of a site, read again after each audit; one audit runs at a time. */
export function useSiteIssues(siteKey: string, language: string) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const interfaceLanguage = i18n.language;
  const client = globalThis.jahia?.apolloClient;
  const [reads, setReads] = useState(0);
  const request = `${siteKey}/${language}/${interfaceLanguage}/${reads}`;
  const [result, setResult] = useState<Result>();
  const [auditing, setAuditing] = useState<string>();
  const [notice, setNotice] = useState<NoticeProps>();
  const stop = useRef<AbortController | null>(null);

  useEffect(() => {
    const done = (outcome: Omit<Result, "request">) => setResult({ request, ...outcome });
    loadIssues(client, siteKey, language, interfaceLanguage).then(
      (data) => done({ data }),
      (error: Error) => done({ error: error.message }),
    );
  }, [request, client, siteKey, language, interfaceLanguage]);

  useEffect(() => () => stop.current?.abort(), []);

  /** Runs the audit `key`, shows the notice it returns, then reads the issues again. */
  const audit = (key: string, run: Audit) => {
    if (!client) {
      return;
    }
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
    data: result?.data,
    error: result?.request === request ? result.error : undefined,
    loading: !result?.data && !result?.error,
    notice,
    auditing,
    audit,
  };
}

type Props = {
  title: string;
  actions?: ReactNode;
  issues: ReturnType<typeof useSiteIssues>;
  children: (data: SiteIssues) => ReactNode;
};

/** A page of jContent on the issues of the site: its loader, its errors and the notice of an audit. */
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
        {issues.data && children(issues.data)}
      </div>
    </LayoutContent>
  );
}
