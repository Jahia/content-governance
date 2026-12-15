import { graphql } from "gql.tada";
import type { Stamp } from "./model.ts";

export type AuditState = ReturnType<typeof graphql.scalar<"ContentGovernanceState">>;

/** `audits` also lists older stamps that hold a failed group. */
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
