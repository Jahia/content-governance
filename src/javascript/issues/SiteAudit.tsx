import { Button, EmptyData, Typography } from "@jahia/moonstone";
import { useMemo } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { auditNotice } from "./auditNotice.ts";
import { AuditSummary } from "./AuditSummary.tsx";
import { groupByCheckGroup } from "./groupIssues.ts";
import { CheckGroupSections } from "./IssueList.tsx";
import { AUDIT_SITE_MUTATION } from "./issues.gql.ts";
import { groupLabel } from "./labels.ts";
import { present } from "./model.ts";
import { SitePage, useSiteIssues } from "./SitePage.tsx";
import styles from "./SitePage.module.css";

type Props = { siteKey: string; language: string };

export default function SiteAudit({ siteKey, language }: Props) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const issues = useSiteIssues(siteKey, language, "SITE");
  const { data, auditing, audit } = issues;
  const checkGroups = useMemo(() => data?.groups ?? [], [data]);
  const groups = useMemo(
    () =>
      groupByCheckGroup(
        checkGroups.map((checkGroup) => checkGroup.uuid),
        data?.site.issues ?? [],
      ),
    [checkGroups, data],
  );

  const auditSite = () =>
    audit("site", (apollo) =>
      apollo
        .mutate({ mutation: AUDIT_SITE_MUTATION, variables: { siteKey, language } })
        .then(({ data: result }) =>
          auditNotice(
            {
              state: "STORED",
              failedGroupUuids: present(result?.contentGovernance.auditSite.failedGroupUuids ?? []),
            },
            (uuid) => (data ? groupLabel(data.labels, uuid) : uuid),
            t,
            i18n.language,
          ),
        ),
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
        const audited = site.site.stamps.lastAudit !== null;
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
