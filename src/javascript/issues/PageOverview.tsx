import { Typography } from "@jahia/moonstone";
import { useMemo } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { auditMainResource } from "../panel/auditMainResource.ts";
import type { NoticeProps } from "./AuditSummary.tsx";
import { countSeverities } from "./groupIssues.ts";
import { SeverityCounts } from "./IssueList.tsx";
import { type Row, rulesChangedAt } from "./loadIssues.ts";
import { jcontentUrl, MainResourceTable } from "./MainResourceTable.tsx";
import { SitePage, useSiteIssues } from "./SitePage.tsx";
import styles from "./SitePage.module.css";

type Props = { siteKey: string; language: string };

/** The pages and main resources of the site, with their counts in each domain. */
export default function PageOverview({ siteKey, language }: Props) {
  const { t } = useTranslation(NAMESPACE);
  const issues = useSiteIssues(siteKey, language);
  const { client, data, auditing, audit } = issues;
  const rules = useMemo(
    () => data?.rules.filter((rule) => rule.scope === "MAIN_RESOURCE") ?? [],
    [data],
  );

  const auditRow = (row: Row) =>
    audit(row.uuid, (apollo, signal) =>
      auditMainResource(apollo, row.path, language, signal).then(
        ({ progress, foreignError }): NoticeProps | undefined => {
          if (foreignError) {
            return { variant: "danger", text: t("panel.foreignError", { error: foreignError }) };
          }
          return progress === "stored" ? undefined : { variant: "warning", text: t("panel.lost") };
        },
      ),
    );

  return (
    <SitePage title={t("issues.pageOverview")} issues={issues}>
      {(site) =>
        site.rules.length === 0 ? (
          <section className={styles.section}>
            <Typography>{t("issues.noRules")}</Typography>
            <a href={jcontentUrl(siteKey, language, `/sites/${siteKey}/contents/`)}>
              <Typography>{t("issues.createRule")}</Typography>
            </a>
          </section>
        ) : (
          <section className={styles.section}>
            <div className={styles.summary}>
              <Typography>
                {t("issues.audited", {
                  count: site.rows.length,
                  audited: site.rows.filter((row) => row.stamps.audits.length > 0).length,
                })}
              </Typography>
              <SeverityCounts {...countSeverities(site.rows.flatMap((row) => row.issues))} />
            </div>
            {client && (
              <MainResourceTable
                client={client}
                siteKey={siteKey}
                language={language}
                rows={site.rows}
                rules={rules}
                rulesChanged={rulesChangedAt(site.labels, site.rules)}
                onAudit={auditRow}
                auditing={auditing}
              />
            )}
          </section>
        )
      }
    </SitePage>
  );
}
