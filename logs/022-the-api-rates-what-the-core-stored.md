# 022 — The core returns what it stored, and the GraphQL API rates it

**Status:** accepted (2026-12-09)

## Decision

- `AuditService` returns the rules together with what an audit stored or found. The GraphQL classes rate the
  issues (`RatedIssue`, package-private in `graphql`): the severity that the rule gives the check now, no issue
  of a disabled check or of a deleted rule, and a mark on the issues of a failed rule
  ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)). The core builds no read model.
- There is one result for each case:
  - `StoredIssues`, the rules and the stored audits, for the reads.
  - `AuditOutcome`, the rules and the one audit that was stored, for the site audit and the foreign issues.
  - `DraftIssues`, the rules and the issues with no stamp, for the node audit, which stores nothing
    ([008](008-content-editor-audits-draft-values.md)).
- `RatedIssue.rate` rates stored audits, and `rateDraft` rates draft issues. No stamp is null on the stored
  path.
- A row of the site view (`MainResourceIssues`) holds its uuid, its path, its stored issues and its running
  audits ([021](021-the-halves-of-an-audit-meet-in-the-store.md)). Every row points to the same list of rules.
- The foreign runner checks the node uuid of an issue with a regular expression of the canonical form, and not
  with `UUID.fromString`, which accepts other forms, such as `1-2-3-4-5`.

## The original

v1 computes the counts of an audit when it stores it ([009](009-foreign-issues-are-bound-to-an-audit.md)).

## Why

The severity of a check and whether it is enabled change without a new audit
([018](018-a-rule-has-checks.md)), so the issues are rated when they are read. When the rating stays next to
the API, the core keeps the use cases and the store keeps the data.
