import type { AuditEnd } from "../panel/auditMainResource.ts";
import type { NoticeProps } from "./AuditSummary.tsx";

type Translate = (key: string, options?: Record<string, string>) => string;

export function auditNotice(
  { state, foreignError, failedGroupUuids }: AuditEnd,
  groupLabel: (uuid: string) => string,
  t: Translate,
  language: string,
): NoticeProps | undefined {
  if (foreignError) {
    return { variant: "danger", text: t("panel.foreignError", { error: foreignError }) };
  }
  if (state === "LOST") {
    return { variant: "warning", text: t("panel.lost") };
  }
  if (failedGroupUuids.length > 0) {
    const groups = new Intl.ListFormat(language).format(failedGroupUuids.map(groupLabel));
    return { variant: "warning", text: t("panel.failedGroups", { groups }) };
  }
  return undefined;
}
