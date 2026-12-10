import { Header, LayoutContent, Loader, Typography } from "@jahia/moonstone";
import { useEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { groupIssues } from "./groupIssues.ts";
import { IssueGroups } from "./IssueGroups.tsx";
import styles from "./IssuesApp.module.css";
import { loadIssues, type SiteIssues } from "./loadIssues.ts";

type Props = { siteKey: string; language: string };

type Result = { request: string; error?: string; data?: SiteIssues };

export default function IssuesApp({ siteKey, language }: Props) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const interfaceLanguage = i18n.language;
  const request = `${siteKey}/${language}/${interfaceLanguage}`;
  const [result, setResult] = useState<Result>();

  useEffect(() => {
    const done = (outcome: Omit<Result, "request">) => setResult({ request, ...outcome });
    loadIssues(globalThis.jahia?.apolloClient, siteKey, language, interfaceLanguage).then(
      (data) => done({ data }),
      (error: Error) => done({ error: error.message }),
    );
  }, [request, siteKey, language, interfaceLanguage]);

  const state = result?.request === request ? result : undefined;
  const data = state?.data;
  const groups = useMemo(() => (data ? groupIssues(data.ruleUuids, data.issues) : []), [data]);

  return (
    <LayoutContent header={<Header title={t("issues.title", { site: siteKey })} />} hasPadding>
      <div className={styles.page}>
        {!state && <Loader size="big" />}
        {state?.error && (
          <Typography className={styles.error}>
            {t("issues.error", { error: state.error })}
          </Typography>
        )}
        {data && groups.length === 0 && <Typography>{t("issues.none")}</Typography>}
        {data && <IssueGroups groups={groups} ruleLabels={data.ruleLabels} showPath />}
      </div>
    </LayoutContent>
  );
}
