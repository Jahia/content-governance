import { Button, EmptyData, OpenInNew, SearchInput, Typography } from "@jahia/moonstone";
import { DataTable, type DataTableColumn } from "@jahia/moonstone/DataTable";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { StateChip } from "./AuditSummary.tsx";
import type { DomainTab } from "./domains.ts";
import { CountColumns } from "./IssueList.tsx";
import { DEFAULT_SORT, type Sort, type TableRow as Row } from "./loadIssues.ts";
import styles from "./MainResourceTable.module.css";

export const PAGE_SIZES = [25, 50, 100];

/** A domain column and the actions read the row: their keys only name them. */
type GridRow = Row & Record<`domain:${string}` | "actions", undefined>;

const DOMAIN = "domain:";
const LAST_AUDIT = "stamps";

// The fewest issues first would list the clean pages: a second click on a domain returns to the default order instead.
function nextSort(sort: Sort, key: string): Sort {
  if (key === LAST_AUDIT) {
    if (sort.by !== "lastAudit") {
      return { by: "lastAudit", ascending: true };
    }
    return sort.ascending ? { by: "lastAudit", ascending: false } : DEFAULT_SORT;
  }
  const domain = key.slice(DOMAIN.length);
  return sort.by === "issues" && sort.domain === domain ? DEFAULT_SORT : { by: "issues", domain };
}

type Props = {
  siteKey: string;
  language: string;
  rows: readonly Row[];
  /** The rows that match the search, on every page. */
  total: number;
  columns: readonly DomainTab[];
  search: string;
  onSearch: (search: string) => void;
  sort: Sort;
  onSort: (sort: Sort) => void;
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
  const { siteKey, language, rows, total, columns, onAudit, auditing } = props;
  const { search, onSearch, sort, onSort, page, onPage, size, onSize } = props;
  const { t, i18n } = useTranslation(NAMESPACE);

  const dataColumns: DataTableColumn<GridRow>[] = [
    {
      key: "path",
      label: t("issues.column.mainResource"),
      render: ({ data: row }) => {
        const { name } = row;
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
      key: `${DOMAIN}${column.key}`,
      label: column.title,
      width: "104px",
      isSortable: true,
      render: ({ data: row }) => {
        const counts = row.counts.get(column.key);
        return counts && <CountColumns counts={counts} />;
      },
    })),
    {
      key: LAST_AUDIT,
      label: t("issues.column.lastAudit"),
      width: "120px",
      isSortable: true,
      render: ({ data: row }) => {
        const latest = row.stamps.lastAudit;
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
    // A column of its own, not a cell after the row: DataTable measures those after each render that changes its
    // data or renderRow, and the header shows them at the wrong width for a frame.
    {
      key: "actions",
      label: "",
      width: "96px",
      align: "right",
      cellProps: { "aria-label": t("issues.column.actions") },
      render: ({ data: row }) => (
        <div className={styles.actions}>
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
        </div>
      ),
    },
  ];

  return (
    <div className={styles.table}>
      <SearchInput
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
        enableSorting
        sortBy={sort.by === "lastAudit" ? LAST_AUDIT : `${DOMAIN}${sort.domain ?? ""}`}
        sortDirection={sort.by === "lastAudit" && sort.ascending ? "ascending" : "descending"}
        onSortChange={(key) => onSort(nextSort(sort, key))}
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
