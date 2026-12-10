import { Button, Close, Loader, Typography } from "@jahia/moonstone";
import { useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { groupIssues } from "../issues/groupIssues.ts";
import { IssueGroups } from "../issues/IssueGroups.tsx";
import type { Client, SiteIssues } from "../issues/loadIssues.ts";
import { auditMainResource } from "./auditMainResource.ts";
import { loadMainResource } from "./loadMainResource.ts";
import styles from "./Panel.module.css";

type Props = {
  client: Client;
  siteKey: string;
  path: string;
  language: string;
  onClose: () => void;
};

type Result = { request: string; error?: string; data?: SiteIssues };

export default function Panel({ client, siteKey, path, language, onClose }: Props) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const interfaceLanguage = i18n.language;
  const [reads, setReads] = useState(0);
  const request = `${interfaceLanguage}/${reads}`;
  const [result, setResult] = useState<Result>();
  const [auditing, setAuditing] = useState(false);
  const [notice, setNotice] = useState<string>();
  const stop = useRef<AbortController | null>(null);

  useEffect(() => {
    const done = (outcome: Omit<Result, "request">) => setResult({ request, ...outcome });
    loadMainResource(client, siteKey, path, language, interfaceLanguage).then(
      (data) => done({ data }),
      (error: Error) => done({ error: error.message }),
    );
  }, [request, client, siteKey, path, language, interfaceLanguage]);

  useEffect(() => () => stop.current?.abort(), []);

  const audit = () => {
    const controller = new AbortController();
    stop.current = controller;
    setAuditing(true);
    setNotice(undefined);
    auditMainResource(client, path, language, controller.signal).then(
      ({ progress, foreignError }) => {
        setNotice(
          foreignError
            ? t("panel.foreignError", { error: foreignError })
            : t(progress === "stored" ? "panel.done" : "panel.lost"),
        );
        setAuditing(false);
        setReads((count) => count + 1);
      },
      (error: Error) => {
        if (!controller.signal.aborted) {
          setNotice(t("panel.auditError", { error: error.message }));
          setAuditing(false);
        }
      },
    );
  };

  const state = result?.request === request ? result : undefined;
  const data = state?.data ?? result?.data;
  const groups = useMemo(() => (data ? groupIssues(data.ruleUuids, data.issues) : []), [data]);

  return (
    <aside className={styles.panel} aria-labelledby="content-governance-panel-title">
      <div className={styles.header}>
        <Typography id="content-governance-panel-title" variant="heading" weight="bold">
          {t("panel.title")}
        </Typography>
        <Button variant="ghost" icon={<Close />} aria-label={t("panel.close")} onClick={onClose} />
      </div>
      <div className={styles.body}>
        <Typography variant="caption" className={styles.path}>
          {path}
        </Typography>
        <div className={styles.actions}>
          <Button
            color="accent"
            label={t("panel.audit")}
            isLoading={auditing}
            isDisabled={auditing}
            onClick={audit}
          />
          {auditing && <Typography>{t("panel.running")}</Typography>}
        </div>
        {notice && <Typography component="output">{notice}</Typography>}
        {!data && !result?.error && <Loader size="big" />}
        {state?.error && (
          <Typography className={styles.error}>
            {t("issues.error", { error: state.error })}
          </Typography>
        )}
        {data && groups.length === 0 && <Typography>{t("panel.none")}</Typography>}
        {data && <IssueGroups groups={groups} ruleLabels={data.ruleLabels} showPath={false} />}
      </div>
    </aside>
  );
}
