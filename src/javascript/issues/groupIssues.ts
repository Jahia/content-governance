export type Issue = {
  ruleUuid: string;
  checkId: string;
  severity: string;
  ruleFailed: boolean;
  message: string;
  path: string;
};

export type CheckGroup = { checkId: string; severity: string; issues: Issue[] };

export type RuleGroup = { ruleUuid: string; count: number; checks: CheckGroup[] };

export function groupIssues(ruleUuids: readonly string[], issues: readonly Issue[]): RuleGroup[] {
  const byRule = new Map<string, Map<string, Issue[]>>();
  for (const issue of issues) {
    const byCheck = byRule.get(issue.ruleUuid) ?? new Map<string, Issue[]>();
    byRule.set(issue.ruleUuid, byCheck);
    byCheck.set(issue.checkId, [...(byCheck.get(issue.checkId) ?? []), issue]);
  }
  const rank = (uuid: string) => {
    const index = ruleUuids.indexOf(uuid);
    return index === -1 ? ruleUuids.length : index;
  };
  return [...byRule.entries()]
    .sort(([a], [b]) => rank(a) - rank(b))
    .map(([ruleUuid, byCheck]) => {
      const checks = [...byCheck.entries()]
        .sort(([a], [b]) => a.localeCompare(b))
        .map(([checkId, checkIssues]) => ({
          checkId,
          severity: checkIssues[0].severity,
          issues: checkIssues,
        }));
      return {
        ruleUuid,
        count: checks.reduce((sum, check) => sum + check.issues.length, 0),
        checks,
      };
    });
}
