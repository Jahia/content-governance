import { type DomainTab, domainTabs, OTHER, tabKeyOf } from "./domains.ts";
import { countSeverities, type Counts } from "./groupIssues.ts";
import type { Issue, Rule } from "./model.ts";

export const domainColumns = (rules: readonly Rule[], issues: readonly Issue[]): DomainTab[] =>
  domainTabs(rules, issues).filter((tab) => tab.key !== OTHER || tab.issues.length > 0);

export function countsByDomain(
  keys: ReadonlyMap<string, string>,
  issues: readonly Issue[],
): Map<string, Counts> {
  const byDomain = new Map<string, Issue[]>();
  for (const issue of issues) {
    const key = tabKeyOf(keys, issue);
    byDomain.set(key, [...(byDomain.get(key) ?? []), issue]);
  }
  return new Map([...byDomain].map(([key, found]) => [key, countSeverities(found)]));
}
