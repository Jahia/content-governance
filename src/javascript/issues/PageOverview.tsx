import { Typography } from "@jahia/moonstone";
import { useEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { auditMainResource } from "../panel/auditMainResource.ts";
import type { NoticeProps } from "./AuditSummary.tsx";
import { domainTabs, OTHER } from "./domains.ts";
import { SeverityCounts } from "./IssueList.tsx";
import { loadMainResources, type MainResourcePage, type TableRow } from "./loadIssues.ts";
import { jcontentUrl, MainResourceTable, PAGE_SIZES } from "./MainResourceTable.tsx";
import { totalCounts } from "./model.ts";
import { SitePage, useSiteIssues } from "./SitePage.tsx";
import styles from "./SitePage.module.css";

const SEARCH_DELAY = 300;

type Props = { siteKey: string; language: string };

type Result = { error?: string; data?: MainResourcePage };

export default function PageOverview({ siteKey, language }: Props) {
  const { t } = useTranslation(NAMESPACE);
  const issues = useSiteIssues(siteKey, language);
  const { client, reads, data, auditing, audit } = issues;
  const [search, setSearch] = useState("");
  const [pathContains, setPathContains] = useState("");
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(PAGE_SIZES[0]);
  const [result, setResult] = useState<Result>();

  useEffect(() => {
    const timer = setTimeout(() => {
      setPathContains(search.trim());
      setPage(1);
    }, SEARCH_DELAY);
    return () => clearTimeout(timer);
  }, [search]);

  useEffect(() => {
    if (!client) {
      return;
    }
    let live = true;
    const offset = (page - 1) * size;
    loadMainResources(client, siteKey, language, { pathContains, offset, limit: size }).then(
      (rows) => live && setResult({ data: rows }),
      (error: Error) => live && setResult((previous) => ({ ...previous, error: error.message })),
    );
    return () => {
      live = false;
    };
  }, [client, siteKey, language, pathContains, page, size, reads]);

  const rows = result?.data;
  const columns = useMemo(
    () =>
      domainTabs(data?.rules.filter((rule) => rule.scope === "MAIN_RESOURCE") ?? [], []).filter(
        (tab) => tab.key !== OTHER || rows?.counts.has(OTHER),
      ),
    [data, rows],
  );

  const auditRow = (row: TableRow) =>
    audit(row.uuid, (apollo, signal) =>
      auditMainResource(apollo, row.path, language, signal).then(
        ({ state, foreignError }): NoticeProps | undefined => {
          if (foreignError) {
            return { variant: "danger", text: t("panel.foreignError", { error: foreignError }) };
          }
          return state === "STORED" ? undefined : { variant: "warning", text: t("panel.lost") };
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
            {result?.error && (
              <Typography className={styles.error}>
                {t("issues.error", { error: result.error })}
              </Typography>
            )}
            {rows && (
              <div className={styles.summary}>
                <Typography>
                  {t("issues.audited", {
                    count: rows.mainResourceCount,
                    audited: rows.auditedCount,
                  })}
                </Typography>
                <SeverityCounts {...totalCounts(rows.counts)} />
              </div>
            )}
            {client && rows && (
              <MainResourceTable
                client={client}
                siteKey={siteKey}
                language={language}
                rows={rows.rows}
                total={rows.total}
                columns={columns}
                search={search}
                onSearch={setSearch}
                page={page}
                onPage={setPage}
                size={size}
                onSize={(next) => {
                  setSize(next);
                  setPage(1);
                }}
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
