# 046 — The API pages, sorts and counts the main resources

**Status:** accepted (2026-12-11), not implemented; the business need open; revises
[039](039-the-site-view-is-a-table-of-the-main-resources.md) and
[043](043-domains-are-tabs-and-sections.md)

## Decision

**The browser never loads a whole list.** It does not read every row of a list to page, sort, filter or
count it. The site view reads every main resource of the site now, 1000 at a time, with all their issues
(`loadIssues.ts`). It then filters the rows by path, sorts them by severity, pages them and counts them in
the browser (`MainResourceTable.tsx`, `PageOverview.tsx`). When the API cannot give what a view needs,
the API changes: the business need is refined first, and the API is shaped to it.

**The counts come from the API.** A count of issues is a business figure, and another client, such as the
MCP server or a report, needs it too:

- the counts of major and minor issues of each main resource, in each domain of the first level: the
  columns of the table, and the labels of the tabs of the panel;
- the same counts for the site, its totals and the number of audited main resources;
- the order of the rows, most major issues first, in the whole site or in one domain, as the tabs of
  [043](043-domains-are-tabs-and-sections.md) filter the table;
- the filter of the rows by path.

The API returns counts per domain, and no tree of domains. `countSeverities`, which counts any severity that
is not major as minor, goes away from the site view.

**The layout stays in the browser.** It arranges the data that the API rated:

- the tabs and the sections, built from `ContentGovernanceRule.domain` and the `rank` of its levels. The
  server already merges the folders of the system site and of the site, and orders them
  ([043](043-domains-are-tabs-and-sections.md));
- the switch between "By content" and "By rule", the order inside a group, major first, and the checks
  with no issue ([035](035-issues-group-by-content-or-by-rule-major-first.md));
- the tab that the panel opens first, the first with a major issue.

Open:

- The business need of the site view: which counts, sorts and filters a contributor uses. It sets the
  fields, the arguments and their paging.
- The cost of the sort: counting the stored issues of every main resource in the database for each page of
  rows, or storing the counts with the audit.
- The state of a row ([045](045-the-api-rates-and-the-browser-presents.md)) as a filter or a sort, once the
  API rates it.

## The original

v1 reads every audit of the site and pages it in the browser (`AuditDashboard.jsx`). It computes the counts
of an audit when it stores it ([009](009-foreign-issues-are-bound-to-an-audit.md)).

## Why

The load of the browser grew with the site, with no bound. `mainResources` takes an offset and a limit, but
it sorts by date of creation and returns no count
([039](039-the-site-view-is-a-table-of-the-main-resources.md)), so the site view could not use them. The
counts and the order existed in one client only.
