import { type DomainTab, domainTabs, OTHER, tabKeyOf } from "./domains.ts";
import { countSeverities, type Counts } from "./groupIssues.ts";
import type { Issue, Rule } from "./model.ts";

/**
 * One column for each domain of the first level of the rules, in the order of the domains; the
 * column of `OTHER` only when an issue falls outside every domain.
 */
export const domainColumns = (rules: readonly Rule[], issues: readonly Issue[]): DomainTab[] =>
  domainTabs(rules, issues).filter((tab) => tab.key !== OTHER || tab.issues.length > 0);

/** The counts of the issues in each domain that holds one, by the keys of `tabKeys`. */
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
