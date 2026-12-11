import { Button, Input, OpenInNew, Pagination, Typography } from "@jahia/moonstone";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { StateChip } from "./AuditSummary.tsx";
import { latestStamps } from "./auditState.ts";
import type { DomainTab } from "./domains.ts";
import { CountColumns } from "./IssueList.tsx";
import { loadNodeLabels, type NodeLabel } from "./labels.ts";
import type { Client, TableRow } from "./loadIssues.ts";
import styles from "./MainResourceTable.module.css";

export const PAGE_SIZES = [25, 50, 100];

type Props = {
  client: Client;
  siteKey: string;
  language: string;
  rows: readonly TableRow[];
  /** The rows that match the search, on every page. */
  total: number;
  columns: readonly DomainTab[];
  search: string;
  onSearch: (search: string) => void;
  page: number;
  onPage: (page: number) => void;
  size: number;
  onSize: (size: number) => void;
  /** Undefined while an audit runs. */
  onAudit?: (row: TableRow) => void;
  auditing?: string;
};

const contextPath = () => window.contextJsParameters?.contextPath ?? "";

export function jcontentUrl(siteKey: string, language: string, path: string): string {
  const site = `/sites/${siteKey}`;
  const relative = path.startsWith(`${site}/`) ? path.slice(site.length) : path;
  const mode = relative.startsWith("/contents/") ? "content-folders" : "pages";
  return `${contextPath()}/jahia/jcontent/${siteKey}/${language}/${mode}${relative}`;
}

export function MainResourceTable(props: Props) {
  const { client, siteKey, language, rows, total, columns, onAudit, auditing } = props;
  const { search, onSearch, page, onPage, size, onSize } = props;
  const { t, i18n } = useTranslation(NAMESPACE);
  const [names, setNames] = useState<Map<string, NodeLabel>>();
  const uuids = rows.map((row) => row.uuid).join(",");

  useEffect(() => {
    let live = true;
    loadNodeLabels(client, uuids ? uuids.split(",") : [], [], language, i18n.language).then(
      (labels) => live && setNames(labels),
    );
    return () => {
      live = false;
    };
  }, [client, uuids, language, i18n.language]);

  return (
    <div className={styles.table}>
      <Input
        variant="search"
        className={styles.search}
        placeholder={t("issues.search")}
        value={search}
        onChange={(event) => onSearch(event.target.value)}
        onClear={() => onSearch("")}
      />
      <table>
        <thead>
          <tr>
            <th>{t("issues.column.mainResource")}</th>
            <th>{t("issues.column.state")}</th>
            {columns.map((column) => (
              <th key={column.key}>{column.title ?? t("domains.other")}</th>
            ))}
            <th>{t("issues.column.lastAudit")}</th>
            <th aria-label={t("issues.column.actions")} />
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => {
            const name = names?.get(row.uuid)?.name;
            const [latest] = latestStamps(row.stamps.audits);
            return (
              <tr key={row.uuid}>
                <td className={styles.name}>
                  <a href={jcontentUrl(siteKey, language, row.path)}>
                    <Typography weight="semiBold">{name ?? row.path}</Typography>
                  </a>
                  {name && (
                    <Typography variant="caption" className={styles.note}>
                      {row.path}
                    </Typography>
                  )}
                </td>
                <td>
                  <StateChip state={row.state} />
                  {row.stamps.running.length > 0 && (
                    <Typography variant="caption" className={styles.note}>
                      {t("issues.running")}
                    </Typography>
                  )}
                </td>
                {columns.map((column) => {
                  const counts = row.counts.get(column.key);
                  return (
                    <td key={column.key}>
                      {counts && <CountColumns counts={counts} />}
                    </td>
                  );
                })}
                <td className={styles.date}>
                  {latest && (
                    <Typography variant="caption">
                      {new Date(latest.timestamp).toLocaleString(i18n.language, {
                        dateStyle: "short",
                        timeStyle: "short",
                      })}
                    </Typography>
                  )}
                </td>
                <td className={styles.rowActions}>
                  <Button
                    variant="ghost"
                    size="small"
                    label={t("panel.audit")}
                    isLoading={auditing === row.uuid}
                    isDisabled={!onAudit || auditing !== undefined}
                    onClick={() => onAudit?.(row)}
                  />
                  <a
                    href={jcontentUrl(siteKey, language, row.path)}
                    className={styles.icon}
                    aria-label={t("issues.open")}
                    title={t("issues.open")}
                  >
                    <OpenInNew />
                  </a>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
      {total === 0 && <Typography>{t("issues.noMatch")}</Typography>}
      {total > PAGE_SIZES[0] && (
        <Pagination
          totalOfItems={total}
          currentPage={page}
          itemsPerPage={size}
          itemsPerPageOptions={PAGE_SIZES}
          onPageChange={onPage}
          onItemsPerPageChange={onSize}
          label={{ itemsPerPage: t("issues.pagination.perPage"), of: t("issues.pagination.of") }}
        />
      )}
    </div>
  );
}
