import { Button, Typography } from "@jahia/moonstone";
import { useMemo } from "react";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import { AuditSummary, type NoticeProps } from "./AuditSummary.tsx";
import { latestStamps } from "./auditState.ts";
import { domainTabs } from "./domains.ts";
import { groupByRule } from "./groupIssues.ts";
import { RuleGroups } from "./IssueList.tsx";
import { AUDIT_SITE_MUTATION } from "./issues.gql.ts";
import { ruleLabel } from "./labels.ts";
import { SitePage, useSiteIssues } from "./SitePage.tsx";
import styles from "./SitePage.module.css";

type Props = { siteKey: string; language: string };

/** The audit of the site rules: when it last ran, and the issues of every domain. */
export default function SiteAudit({ siteKey, language }: Props) {
  const { t } = useTranslation(NAMESPACE);
  const issues = useSiteIssues(siteKey, language);
  const { data, auditing, audit } = issues;
  const rules = useMemo(() => data?.rules.filter((rule) => rule.scope === "SITE") ?? [], [data]);
  const groups = useMemo(() => {
    const order = domainTabs(rules, []).flatMap((tab) => tab.rules.map((rule) => rule.uuid));
    return groupByRule(order, data?.site.issues ?? []);
  }, [rules, data]);

  const auditSite = () =>
    audit("site", (apollo) =>
      apollo
        .mutate({ mutation: AUDIT_SITE_MUTATION, variables: { siteKey, language } })
        .then(({ data: result }): NoticeProps | undefined => {
          const failed = (result?.contentGovernance.auditSite.failedRuleUuids ?? [])
            .flatMap((uuid) => (uuid && data ? [ruleLabel(data.labels, uuid)] : []))
            .join(", ");
          return failed
            ? { variant: "warning", text: t("panel.failedRules", { rules: failed }) }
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
      actions={rules.length > 0 ? button : undefined}
      issues={issues}
    >
      {(site) => {
        if (rules.length === 0) {
          return <Typography>{t("issues.noSiteRules")}</Typography>;
        }
        const audited = latestStamps(site.site.stamps.audits).length > 0;
        return (
          <section className={styles.section}>
            {audited ? (
              <AuditSummary state={undefined} stamps={site.site.stamps} />
            ) : (
              <Typography>{t("issues.siteNotAudited")}</Typography>
            )}
            {audited && groups.length === 0 && <Typography>{t("issues.siteNone")}</Typography>}
            <RuleGroups groups={groups} labels={site.labels} showPath={false} />
          </section>
        );
      }}
    </SitePage>
  );
}
