import { Banner, Chip, Typography } from "@jahia/moonstone";
import { useTranslation } from "react-i18next";
import { NAMESPACE } from "../i18n.ts";
import styles from "./AuditSummary.module.css";
import type { AuditState } from "./auditState.ts";
import type { Stamps } from "./model.ts";

const STATES = {
  RELEVANT: { key: "relevant", color: "success" },
  OUTDATED: { key: "outdated", color: "default" },
  NOT_AUDITED: { key: "notAudited", color: "default" },
} as const;

const known = (state: AuditState | undefined) =>
  state === undefined ? undefined : (STATES as Partial<typeof STATES>)[state];

export function StateChip({ state }: { state: AuditState | undefined }) {
  const { t } = useTranslation(NAMESPACE);
  const shown = known(state);
  return shown ? (
    <Chip
      color={shown.color}
      label={t(`issues.state.${shown.key}`)}
      title={state === "RELEVANT" ? undefined : t(`issues.stateHelp.${shown.key}`)}
    />
  ) : null;
}

export const formatDate = (date: string, interfaceLanguage: string) =>
  new Date(date).toLocaleString(interfaceLanguage, { dateStyle: "medium", timeStyle: "short" });

export function AuditSummary({ state, stamps }: { state: AuditState | undefined; stamps: Stamps }) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const latest = stamps.lastAudit;
  const help = state === "RELEVANT" ? undefined : known(state);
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
      {help && (
        <Typography variant="caption" className={styles.note}>
          {t(`issues.stateHelp.${help.key}`)}
        </Typography>
      )}
    </div>
  );
}

export function LastAudit({ stamps }: { stamps: Stamps }) {
  const { t, i18n } = useTranslation(NAMESPACE);
  const latest = stamps.lastAudit;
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

/** An audit that succeeds shows its new date instead. */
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
