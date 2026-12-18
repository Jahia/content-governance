# 020 — A rule that cannot run keeps its issues

**Status:** accepted (2026-12-09)

## Decision

An audit records, for each of its rules, whether the rule ran or could not run. A rule could not run when
its server inspector throws, when the server half of the audit cannot run at all, or when the browser reports
it as failed in a foreign audit. The browser reports each rule as ran or as failed, so a rule that it skipped
cannot pass for one that ran ([009](009-foreign-issues-are-bound-to-an-audit.md)).

- The issues of a rule that ran replace its stored issues, as before
  ([013](013-issues-are-the-current-state.md)).
- A rule that could not run keeps its stored issues, under the stamp of the older audit that created them.
  The stamp of the new audit lists the rule as failed.
- A stored issue whose rule failed in the latest audit of its origin is marked: it may be outdated. A rule
  that failed and had no issue shows as failed in the stamp, so the site view can mark its cell instead of
  showing a check that passes.
- The next audit in which the rule runs replaces its issues and clears the mark.

In code, `Replacement.failedRuleUuids` and `StoredAudit.failedRuleUuids` carry the failed rules, and
`RatedIssue.ruleFailed` marks an issue. The GraphQL API exposes `failedRuleUuids` on an audit and on the
answer of `auditSite`, and `submitForeignIssues` takes the rules of a foreign audit that ran and those that
failed.
The contract of the issue store checks the behaviour (`dev/store-contract.groovy`).

## The original

v1 stores each audit as a whole run ([013](013-issues-are-the-current-state.md)). How v1 shows a rule that
crashed was not checked.

The first version of content governance 2 logged the error of a failing inspector and replaced the issues of
its rules with nothing. The page then showed as audited, relevant and passing that rule
([016](016-issues-are-relevant-until-their-inputs-change.md)).

## Why

A contributor trusts a check that passes. Erasing the issues of a rule that did not run turns an error of the
server or the browser into a false pass, which is worse than an outdated issue that says so.
