import { Button, EmptyData, Typography } from "@jahia/moonstone";
import { useMemo } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { AuditSummary, type NoticeProps } from "./AuditSummary.tsx";
import { latestStamps } from "./auditState.ts";
import { domainTabs } from "./domains.ts";
import { groupByCheckGroup } from "./groupIssues.ts";
import { CheckGroupSections } from "./IssueList.tsx";
import { AUDIT_SITE_MUTATION } from "./issues.gql.ts";
import { groupLabel } from "./labels.ts";
import { SitePage, useSiteIssues } from "./SitePage.tsx";
import styles from "./SitePage.module.css";

type Props = { siteKey: string; language: string };

export default function SiteAudit({ siteKey, language }: Props) {
  const { t } = useTranslation(NAMESPACE);
  const issues = useSiteIssues(siteKey, language);
  const { data, auditing, audit } = issues;
  const checkGroups = useMemo(
    () => data?.groups.filter((checkGroup) => checkGroup.scope === "SITE") ?? [],
    [data],
  );
  const groups = useMemo(() => {
    const order = domainTabs(checkGroups, []).flatMap((tab) =>
      tab.groups.map((checkGroup) => checkGroup.uuid),
    );
    return groupByCheckGroup(order, data?.site.issues ?? []);
  }, [checkGroups, data]);

  const auditSite = () =>
    audit("site", (apollo) =>
      apollo
        .mutate({ mutation: AUDIT_SITE_MUTATION, variables: { siteKey, language } })
        .then(({ data: result }): NoticeProps | undefined => {
          const failed = (result?.contentGovernance.auditSite.failedGroupUuids ?? [])
            .flatMap((uuid) => (uuid && data ? [groupLabel(data.labels, uuid)] : []))
            .join(", ");
          return failed
            ? { variant: "warning", text: t("panel.failedGroups", { groups: failed }) }
            : undefined;
        }),
    );

  const button = (
    <Button
      color="accent"
      size="big"
      label={t("issues.auditSite")}
      isLoading={auditing === "site"}
      isDisabled={auditing !== undefined}
      onClick={auditSite}
    />
  );

  return (
    <SitePage
      title={t("issues.siteAudit")}
      actions={checkGroups.length > 0 ? button : undefined}
      issues={issues}
    >
      {(site) => {
        if (checkGroups.length === 0) {
          return <Typography>{t("issues.noSiteGroups")}</Typography>;
        }
        const audited = latestStamps(site.site.stamps.audits).length > 0;
        return (
          <section className={styles.section}>
            {audited ? (
              <AuditSummary state={undefined} stamps={site.site.stamps} />
            ) : (
              <Typography>{t("issues.siteNotAudited")}</Typography>
            )}
            {audited && groups.length === 0 && (
              <EmptyData title={t("issues.noIssue")} message={t("issues.siteNone")} />
            )}
            <CheckGroupSections groups={groups} labels={site.labels} showPath={false} />
          </section>
        );
      }}
    </SitePage>
  );
}
