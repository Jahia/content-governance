import { type FragmentOf, readFragment } from "gql.tada";
import { IssueFields, RuleFields, StampFields } from "./issues.gql.ts";

export type Target = {
  nodeUuid: string | null;
  property: string | null;
  selector: string | null;
};

export type Issue = {
  ruleUuid: string;
  checkId: string;
  severity: string;
  ruleFailed: boolean;
  message: string;
  target: Target;
  /** The main resource of the issue, or the site for a site rule. */
  path: string;
  /** The markup of the element of the issue, when a foreign rule found it in the rendered page. */
  html?: string;
};

/** `rank` is its position among the folders of its parent. */
export type DomainLevel = { name: string; path: string; rank: number | null; title: string };

/** The folders from `contents/content-governance` to a rule: the first level is a tab, the second a section. */
export type Domain = { path: string; levels: DomainLevel[] };

/** An enabled check of a rule; `label` comes from its inspector, null when none is known. */
export type Check = { id: string; severity: string; label: string | null };

export type Rule = {
  uuid: string;
  nodeType: string;
  scope: string;
  title: string;
  advice: string | null;
  domain: Domain | null;
  checks: Check[];
};

export type Stamp = { origin: string; auditId: string; user: string; timestamp: string };

export type Running = { origin: string; auditId: string; user: string; startedAt: string };

export type Stamps = { audits: Stamp[]; running: Running[] };

export const present = <T>(items: readonly (T | null | undefined)[]): T[] =>
  items.filter((item): item is T => item !== null && item !== undefined);

export const toIssues = (
  path: string,
  issues: readonly (FragmentOf<typeof IssueFields> | null)[],
): Issue[] =>
  present(issues).map((fields) => {
    const { target, ...issue } = readFragment(IssueFields, fields);
    const selector = present(target.locator).find((entry) => entry.key === "selector")?.value;
    return {
      ...issue,
      path,
      target: {
        nodeUuid: target.nodeUuid ?? null,
        property: target.property ?? null,
        selector: selector ?? null,
      },
    };
  });

export const toRules = (rules: readonly (FragmentOf<typeof RuleFields> | null)[]): Rule[] =>
  present(rules).map((fields) => {
    const { domain, checks, ...rule } = readFragment(RuleFields, fields);
    return {
      ...rule,
      advice: rule.advice ?? null,
      domain: domain ? { path: domain.path, levels: present(domain.levels) } : null,
      checks: present(checks).map((check) => ({ ...check, label: check.label ?? null })),
    };
  });

export const toStamps = (row: FragmentOf<typeof StampFields>): Stamps => {
  const { audits, running } = readFragment(StampFields, row);
  return { audits: present(audits), running: present(running) };
};
