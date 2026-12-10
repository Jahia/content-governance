import {
  Button,
  ChevronDown,
  ChevronRight,
  Input,
  OpenInNew,
  Pagination,
  Typography,
} from "@jahia/moonstone";
import { useEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { formatDate, StateChip } from "./AuditSummary.tsx";
import { auditState, latestStamps } from "./auditState.ts";
import { bySeverity, countSeverities, groupByRule } from "./groupIssues.ts";
import { RuleGroups, SeverityCounts } from "./IssueList.tsx";
import { type Labels, loadNodeLabels, type NodeLabel } from "./labels.ts";
import { type Client, loadLastChanges, type Row } from "./loadIssues.ts";
import styles from "./MainResourceTable.module.css";

const PAGE_SIZES = [25, 50, 100];

type Props = {
  client: Client;
  siteKey: string;
  language: string;
  rows: readonly Row[];
  ruleUuids: readonly string[];
  labels: Labels;
  rulesChanged: number | undefined;
  /** Audits one main resource; undefined while an audit runs. */
  onAudit?: (row: Row) => void;
  auditing?: string;
};

type Details = { names: Map<string, NodeLabel>; changes: Map<string, number | undefined> };

const contextPath = () => window.contextJsParameters?.contextPath ?? "";

/** The jContent URL of a main resource: under the pages, or under the content folders. */
export function jcontentUrl(siteKey: string, language: string, path: string): string {
  const site = `/sites/${siteKey}`;
  const relative = path.startsWith(`${site}/`) ? path.slice(site.length) : path;
  const mode = relative.startsWith("/contents/") ? "content-folders" : "pages";
  return `${contextPath()}/jahia/jcontent/${siteKey}/${language}/${mode}${relative}`;
}

/** One row for each main resource of the site: its state and counts, the most major issues first. */
export function MainResourceTable(props: Props) {
  const { client, siteKey, language, rows, ruleUuids, labels, rulesChanged, onAudit, auditing } =
    props;
  const { t, i18n } = useTranslation(NAMESPACE);
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(PAGE_SIZES[0]);
  const [open, setOpen] = useState<string>();
  const [details, setDetails] = useState<Details>();

  const sorted = useMemo(() => {
    const needle = search.trim().toLowerCase();
    return rows
      .filter((row) => !needle || row.path.toLowerCase().includes(needle))
      .map((row) => ({ row, counts: countSeverities(row.issues) }))
      .sort((a, b) => bySeverity(a.counts, b.counts) || a.row.path.localeCompare(b.row.path));
  }, [rows, search]);
  const visible = sorted.slice((page - 1) * size, page * size);
  const uuids = visible.map(({ row }) => row.uuid).join(",");

  // Names and dates of change cost a read of each main resource: only the rows shown read them.
  useEffect(() => {
    const list = uuids ? uuids.split(",") : [];
    let live = true;
    Promise.all([
      loadNodeLabels(client, list, [], language, i18n.language),
      loadLastChanges(client, list, language, rulesChanged).catch(() => new Map()),
    ]).then(([names, changes]) => live && setDetails({ names, changes }));
    return () => {
      live = false;
    };
  }, [client, uuids, language, i18n.language, rulesChanged]);

  return (
    <div className={styles.table}>
      <Input
        variant="search"
        className={styles.search}
        placeholder={t("issues.search")}
        value={search}
        onChange={(event) => {
          setSearch(event.target.value);
          setPage(1);
        }}
        onClear={() => setSearch("")}
      />
      <table>
        <thead>
          <tr>
            <th aria-label={t("issues.column.open")} />
            <th>{t("issues.column.mainResource")}</th>
            <th>{t("issues.column.state")}</th>
            <th>{t("issues.column.issues")}</th>
            <th>{t("issues.column.lastAudit")}</th>
            <th aria-label={t("issues.column.actions")} />
          </tr>
        </thead>
        <tbody>
          {visible.map(({ row, counts }) => {
            const isOpen = open === row.uuid;
            const name = details?.names.get(row.uuid)?.name;
            const [latest] = latestStamps(row.stamps.audits);
            const state = auditState(row.stamps, details?.changes.get(row.uuid));
            return [
              <tr key={row.uuid} className={isOpen ? styles.open : undefined}>
                <td>
                  {row.issues.length > 0 && (
                    <Button
                      variant="ghost"
                      size="small"
                      icon={isOpen ? <ChevronDown /> : <ChevronRight />}
                      aria-expanded={isOpen}
                      aria-label={t(isOpen ? "issues.collapse" : "issues.expand")}
                      onClick={() => setOpen(isOpen ? undefined : row.uuid)}
                    />
                  )}
                </td>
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
                  <StateChip state={state} />
                  {row.stamps.running.length > 0 && (
                    <Typography variant="caption" className={styles.note}>
                      {t("issues.running")}
                    </Typography>
                  )}
                </td>
                <td>
                  <SeverityCounts {...counts} />
                  {state === "relevant" && row.issues.length === 0 && (
                    <Typography variant="caption" className={styles.note}>
                      {t("issues.noIssue")}
                    </Typography>
                  )}
                </td>
                <td>
                  {latest && (
                    <Typography variant="caption">
                      {formatDate(latest.timestamp, i18n.language)}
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
              </tr>,
              isOpen && (
                <tr key={`${row.uuid}/issues`} className={styles.details}>
                  <td colSpan={6}>
                    <RuleGroups
                      groups={groupByRule(ruleUuids, row.issues)}
                      labels={labels}
                      showPath={false}
                    />
                  </td>
                </tr>
              ),
            ];
          })}
        </tbody>
      </table>
      {sorted.length === 0 && <Typography>{t("issues.noMatch")}</Typography>}
      {sorted.length > PAGE_SIZES[0] && (
        <Pagination
          totalOfItems={sorted.length}
          currentPage={page}
          itemsPerPage={size}
          itemsPerPageOptions={PAGE_SIZES}
          onPageChange={setPage}
          onItemsPerPageChange={(next) => {
            setSize(next);
            setPage(1);
          }}
          label={{ itemsPerPage: t("issues.pagination.perPage"), of: t("issues.pagination.of") }}
        />
      )}
    </div>
  );
}
