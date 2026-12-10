import type { Stamp, Stamps } from "./model.ts";

export type AuditState = "relevant" | "outdated" | "notAudited";

/** The latest stamp of each origin: `audits` also lists older stamps that hold a failed rule. */
export function latestStamps(audits: readonly Stamp[]): Stamp[] {
  const latest = new Map<string, Stamp>();
  for (const stamp of audits) {
    const known = latest.get(stamp.origin);
    if (!known || Date.parse(stamp.timestamp) > Date.parse(known.timestamp)) {
      latest.set(stamp.origin, stamp);
    }
  }
  return [...latest.values()].sort((a, b) => Date.parse(b.timestamp) - Date.parse(a.timestamp));
}

/**
 * Whether the stored issues still describe the main resource: an audit is dated by its start, so a
 * change at or after the start of its oldest half makes it outdated. `lastChange` is the latest
 * change of the main resource, its content and its rules; undefined while it is not read.
 */
export function auditState(stamps: Stamps, lastChange: number | undefined): AuditState | undefined {
  const latest = latestStamps(stamps.audits);
  if (latest.length === 0) {
    return "notAudited";
  }
  if (lastChange === undefined) {
    return undefined;
  }
  const oldest = Math.min(...latest.map((stamp) => Date.parse(stamp.timestamp)));
  return lastChange >= oldest ? "outdated" : "relevant";
}

/** The latest of some dates, as milliseconds; undefined when none is valid. */
export function latestDate(dates: readonly (string | null | undefined)[]): number | undefined {
  const times = dates.map((date) => (date ? Date.parse(date) : Number.NaN));
  const valid = times.filter((time) => !Number.isNaN(time));
  return valid.length === 0 ? undefined : Math.max(...valid);
}
