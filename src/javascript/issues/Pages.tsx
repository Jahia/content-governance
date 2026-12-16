import { Button, Typography } from "@jahia/moonstone";
import { useEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { auditMainResource } from "../panel/auditMainResource.ts";
import { auditNotice } from "./auditNotice.ts";
import { domainTabs } from "./domains.ts";
import { groupLabel } from "./labels.ts";
import { SeverityCounts } from "./IssueList.tsx";
import {
  DEFAULT_SORT,
  loadMainResources,
  type MainResourcePage,
  type Sort,
  type TableRow,
} from "./loadIssues.ts";
import { jcontentUrl, MainResourceTable, PAGE_SIZES } from "./MainResourceTable.tsx";
import { totalCounts } from "./model.ts";
import { SitePage, useSiteIssues } from "./SitePage.tsx";
import styles from "./SitePage.module.css";
import { useAuditAll } from "./useAuditAll.ts";

const LISTED_PATHS = 5;

const SEARCH_DELAY = 300;

type Props = { siteKey: string; language: string };

type Result = { error?: string; data?: MainResourcePage };

export default function Pages({ siteKey, language }: Props) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const issues = useSiteIssues(siteKey, language, "MAIN_RESOURCE");
  const { client, reads, data, auditing, audit } = issues;
  const [search, setSearch] = useState("");
  const [pathContains, setPathContains] = useState("");
  const [sort, setSort] = useState<Sort>(DEFAULT_SORT);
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
    let live = true;
    const offset = (page - 1) * size;
    loadMainResources(client, siteKey, language, {
      pathContains,
      sort,
      offset,
      limit: size,
    }).then(
      (rows) => live && setResult({ data: rows }),
      (error: Error) => live && setResult((previous) => ({ ...previous, error: error.message })),
    );
    return () => {
      live = false;
    };
  }, [client, siteKey, language, pathContains, sort, page, size, reads]);

  const rows = result?.data;
  const auditAll = useAuditAll({
    client,
    siteKey,
    language,
    counts: rows,
    onAudited: issues.refresh,
    onEnd: ({ total, incomplete }) =>
      issues.setNotice(
        incomplete.length === 0
          ? undefined
          : {
              variant: "warning",
              text: t("issues.auditAllIncomplete", {
                count: incomplete.length,
                total,
                paths: new Intl.ListFormat(i18n.language).format([
                  ...incomplete.slice(0, LISTED_PATHS),
                  ...(incomplete.length > LISTED_PATHS
                    ? [t("issues.more", { count: incomplete.length - LISTED_PATHS })]
                    : []),
                ]),
              }),
            },
      ),
    onError: (error) =>
      issues.setNotice({
        variant: "danger",
        text: t("panel.auditError", { error: error.message }),
      }),
  });
  const { run } = auditAll;
  const columns = useMemo(() => domainTabs(data?.groups ?? [], []), [data]);

  const auditRow = (row: TableRow) =>
    audit(row.uuid, (apollo, signal) =>
      auditMainResource(apollo, row.path, language, signal).then((end) =>
        auditNotice(end, (uuid) => (data ? groupLabel(data.labels, uuid) : uuid), t, i18n.language),
      ),
    );

  return (
    <SitePage title={t("issues.pages")} issues={issues}>
      {(site) =>
        site.groups.length === 0 ? (
          <section className={styles.section}>
            <Typography>{t("issues.noGroups")}</Typography>
            <a href={jcontentUrl(siteKey, language, `/sites/${siteKey}/contents/`)}>
              <Typography>{t("issues.createGroup")}</Typography>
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
                <AuditAllControl
                  {...auditAll}
                  isDisabled={auditing !== undefined || auditAll.allRelevant === undefined}
                />
              </div>
            )}
            {rows && (
              <MainResourceTable
                siteKey={siteKey}
                language={language}
                rows={rows.rows}
                total={rows.total}
                columns={columns}
                search={search}
                onSearch={setSearch}
                sort={sort}
                onSort={(next) => {
                  setSort(next);
                  setPage(1);
                }}
                page={page}
                onPage={setPage}
                size={size}
                onSize={(next) => {
                  setSize(next);
                  setPage(1);
                }}
                onAudit={run ? undefined : auditRow}
                auditing={run ? (run.current?.uuid ?? "") : auditing}
              />
            )}
          </section>
        )
      }
    </SitePage>
  );
}

function AuditAllControl({
  run,
  allRelevant,
  start,
  cancel,
  isDisabled,
}: ReturnType<typeof useAuditAll> & { isDisabled: boolean }) {
  const { t } = useTranslation(NAMESPACE);
  if (!run) {
    return (
      <Button
        className={styles.auditAll}
        color={allRelevant ? "default" : "accent"}
        label={t(allRelevant ? "issues.reauditAll" : "issues.auditAll")}
        isDisabled={isDisabled}
        onClick={start}
      />
    );
  }
  const label =
    run.total === undefined
      ? t("issues.auditAllListing")
      : t("issues.auditAllProgress", { done: run.done, count: run.total });
  return (
    <div className={styles.auditAll}>
      <div className={styles.progress}>
        <Typography component="output" variant="caption">
          {label}
        </Typography>
        <progress
          aria-label={label}
          max={run.total}
          value={run.total === undefined ? undefined : run.done}
        />
        {run.current && (
          <Typography variant="caption" className={styles.current} title={run.current.path}>
            {run.current.path}
          </Typography>
        )}
      </div>
      <Button variant="outlined" label={t("issues.auditAllCancel")} onClick={cancel} />
    </div>
  );
}
