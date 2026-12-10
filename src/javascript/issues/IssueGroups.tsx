import { Chip, Typography } from "@jahia/moonstone";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import type { RuleGroup } from "./groupIssues.ts";
import styles from "./IssuesApp.module.css";

type Props = {
  groups: readonly RuleGroup[];
  ruleLabels: ReadonlyMap<string, string>;
  showPath: boolean;
};

export function IssueGroups({ groups, ruleLabels, showPath }: Props) {
  const { t } = useTranslation(NAMESPACE);
  return groups.map((rule) => (
    <section key={rule.ruleUuid} className={styles.rule}>
      <Typography variant="heading" weight="bold">
        {ruleLabels.get(rule.ruleUuid) ?? rule.ruleUuid} ({rule.count})
      </Typography>
      {rule.checks.map((check) => (
        <div key={check.checkId} className={styles.check}>
          <div className={styles.checkHeader}>
            <Typography variant="subheading" weight="semiBold">
              {check.checkId} ({check.issues.length})
            </Typography>
            <Chip
              color={check.severity === "MAJOR" ? "danger" : "warning"}
              label={t(`issues.severity.${check.severity}`)}
            />
          </div>
          <ul className={styles.issues}>
            {check.issues.map((issue, index) => {
              const notes = [
                ...(showPath ? [issue.path] : []),
                ...(issue.ruleFailed ? [t("issues.ruleFailed")] : []),
              ];
              return (
                <li key={`${issue.path}/${index}`} className={styles.issue}>
                  <Typography>{issue.message}</Typography>
                  {notes.length > 0 && (
                    <Typography variant="caption" className={styles.path}>
                      {notes.join(" · ")}
                    </Typography>
                  )}
                </li>
              );
            })}
          </ul>
        </div>
      ))}
    </section>
  ));
}
