export type Half = "SERVER" | "FOREIGN";

type Stamp = { origin: string; auditId: string } | null;

export type AuditRow = { audits: readonly Stamp[]; running: readonly Stamp[] };

export type AuditProgress = "running" | "stored" | "lost";

export function auditProgress(
  row: AuditRow,
  auditId: string,
  halves: readonly Half[],
): AuditProgress {
  const lists = (stamps: readonly Stamp[], half: Half) =>
    stamps.some((stamp) => stamp?.auditId === auditId && stamp.origin === half);
  if (halves.some((half) => lists(row.running, half))) {
    return "running";
  }
  return halves.every((half) => lists(row.audits, half)) ? "stored" : "lost";
}
