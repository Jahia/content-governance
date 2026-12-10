import { Banner, Chip, Typography } from "@jahia/moonstone";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import styles from "./AuditSummary.module.css";
import { type AuditState, latestStamps } from "./auditState.ts";
import type { Stamps } from "./model.ts";

const STATE_COLORS = { relevant: "success", outdated: "warning", notAudited: "default" } as const;

export function StateChip({ state }: { state: AuditState | undefined }) {
  const { t } = useTranslation(NAMESPACE);
  return state ? (
    <Chip
      color={STATE_COLORS[state]}
      label={t(`issues.state.${state}`)}
      title={state === "relevant" ? undefined : t(`issues.stateHelp.${state}`)}
    />
  ) : null;
}

export const formatDate = (date: string, interfaceLanguage: string) =>
  new Date(date).toLocaleString(interfaceLanguage, { dateStyle: "medium", timeStyle: "short" });

/** The state of the stored issues of a main resource, and when and by whom its last audit ran. */
export function AuditSummary({ state, stamps }: { state: AuditState | undefined; stamps: Stamps }) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const [latest] = latestStamps(stamps.audits);
  return (
    <div className={styles.summary}>
      <div className={styles.line}>
        <StateChip state={state} />
        {latest && (
          <Typography variant="caption" className={styles.note}>
            {t("issues.lastAudit", {
              date: formatDate(latest.timestamp, i18n.language),
              user: latest.user,
            })}
          </Typography>
        )}
      </div>
      {state && state !== "relevant" && (
        <Typography variant="caption" className={styles.note}>
          {t(`issues.stateHelp.${state}`)}
        </Typography>
      )}
    </div>
  );
}

/** When and by whom the last audit ran, short; the full date in its title. */
export function LastAudit({ stamps }: { stamps: Stamps }) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const [latest] = latestStamps(stamps.audits);
  if (!latest) {
    return null;
  }
  const short = new Date(latest.timestamp).toLocaleString(i18n.language, {
    dateStyle: "short",
    timeStyle: "short",
  });
  return (
    <Typography
      variant="caption"
      className={styles.note}
      title={t("issues.lastAudit", {
        date: formatDate(latest.timestamp, i18n.language),
        user: latest.user,
      })}
    >
      {`${short} · ${latest.user}`}
    </Typography>
  );
}

/** A warning or an error of an audit; an audit that succeeds shows its new date instead. */
export type NoticeProps = { variant: "warning" | "danger"; text: string };

export function Notice({ variant, text }: NoticeProps) {
  const { t } = useTranslation(NAMESPACE);
  return (
    <Banner
      variant={variant}
      title={t(`panel.notice.${variant}`)}
      role={variant === "danger" ? "alert" : "status"}
    >
      {text}
    </Banner>
  );
}
