# 070 — A long list keeps its first issues

**Status:** accepted (2026-12-16), implemented (2026-12-16); revises
[038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md)
and [045](045-the-api-rates-and-the-browser-presents.md)

## Decision

- **Each check of a foreign group keeps its first 100 issues.** Past 100, the issues of a check are cut, in the
  order in which its inspector found them. The browser cuts before it sends, and `ForeignRunner` cuts any
  submission the same way, whoever sends it. A server inspector is code of a module and is not cut.
- **Length never refuses or fails.** No submission is refused and no group fails because a check has too many
  issues. The store keeps no count of the issues cut.

## The original

Ecodesign kept at most 100 issues per check in the browser ([032](032-checks-of-the-rendered-page-run-in-the-browser.md)).
`ForeignRunner` accepted at most 1000 issues per submission, and a group with more issues than that was reported
as failed ([038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md)), so above 1000 every group with an issue
failed.

## Why

The developer: "instead of refusing long lists we should just keep the N first elements", per check, with no total.
A contributor fixes the first issues of a check before the next ones, and a failed group keeps issues that are
older still ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)). 100 is the cap Ecodesign already applies.
