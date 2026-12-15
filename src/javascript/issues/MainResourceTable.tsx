import { Button, EmptyData, Input, OpenInNew, Typography } from "@jahia/moonstone";
import {
  DataTable,
  type DataTableColumn,
  TableCellActions,
  TableRow,
} from "@jahia/moonstone/DataTable";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { StateChip } from "./AuditSummary.tsx";
import { latestStamps } from "./auditState.ts";
import type { DomainTab } from "./domains.ts";
import { CountColumns } from "./IssueList.tsx";
import { loadNodeLabels, type NodeLabel } from "./labels.ts";
import type { Client, TableRow as Row } from "./loadIssues.ts";
import styles from "./MainResourceTable.module.css";

export const PAGE_SIZES = [25, 50, 100];

/** A domain column reads the counts of the row: its key only names it. */
type GridRow = Row & Record<`domain:${string}`, undefined>;

type Props = {
  client: Client;
  siteKey: string;
  language: string;
  rows: readonly Row[];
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
  onAudit?: (row: Row) => void;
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

  const dataColumns: DataTableColumn<GridRow>[] = [
    {
      key: "path",
      label: t("issues.column.mainResource"),
      render: ({ data: row }) => {
        const name = names?.get(row.uuid)?.name;
        return (
          <div className={styles.name}>
            <a href={jcontentUrl(siteKey, language, row.path)}>
              <Typography weight="semiBold" className={styles.ellipsis}>
                {name ?? row.path}
              </Typography>
            </a>
            {name && (
              <Typography variant="caption" className={styles.note}>
                {row.path}
              </Typography>
            )}
          </div>
        );
      },
    },
    {
      key: "state",
      label: t("issues.column.state"),
      width: "104px",
      render: ({ data: row }) => (
        <div>
          <StateChip state={row.state} />
          {row.stamps.running.length > 0 && (
            <Typography variant="caption" className={styles.note}>
              {t("issues.running")}
            </Typography>
          )}
        </div>
      ),
    },
    ...columns.map((column): DataTableColumn<GridRow> => ({
      key: `domain:${column.key}`,
      label: column.title ?? t("domains.other"),
      width: "104px",
      render: ({ data: row }) => {
        const counts = row.counts.get(column.key);
        return counts && <CountColumns counts={counts} />;
      },
    })),
    {
      key: "stamps",
      label: t("issues.column.lastAudit"),
      width: "120px",
      render: ({ data: row }) => {
        const [latest] = latestStamps(row.stamps.audits);
        return (
          latest && (
            <Typography variant="caption" className={styles.date}>
              {new Date(latest.timestamp).toLocaleString(i18n.language, {
                dateStyle: "short",
                timeStyle: "short",
              })}
            </Typography>
          )
        );
      },
    },
  ];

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
      <DataTable<GridRow>
        className={styles.grid}
        primaryKey="uuid"
        data={rows as GridRow[]}
        columns={dataColumns}
        renderRow={({ id, data: row, render }) => (
          <TableRow key={id}>
            {render({
              after: (
                <TableCellActions
                  key="actions"
                  width="auto"
                  aria-label={t("issues.column.actions")}
                  actions={
                    <>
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
                    </>
                  }
                />
              ),
            })}
          </TableRow>
        )}
        {...(total > PAGE_SIZES[0]
          ? {
              enablePagination: true,
              totalItems: total,
              currentPage: page,
              itemsPerPage: size,
              itemsPerPageOptions: PAGE_SIZES,
              onPageChange: onPage,
              onItemsPerPageChange: onSize,
              i18n: { itemsPerPage: t("issues.pagination.perPage"), of: t("issues.pagination.of") },
            }
          : { enablePagination: false })}
      />
      {total === 0 && <EmptyData title={t("issues.noMatchTitle")} message={t("issues.noMatch")} />}
    </div>
  );
}
