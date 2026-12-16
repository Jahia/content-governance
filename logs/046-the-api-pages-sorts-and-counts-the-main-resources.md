# 046 — The API pages, sorts and counts the main resources

**Status:** accepted (2026-12-11); implemented (2026-12-11); the business need open; revises
[039](039-the-site-view-is-a-table-of-the-main-resources.md) and the tabs of
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md); revised by
[064](064-a-numeric-check-holds-a-minor-and-a-major-threshold.md): the count of a graded check is banded in SQL; by
[066](066-groups-of-checks-live-in-a-tree-of-module-types.md): every page group has a domain, and a site group counts
nowhere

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
- the order of the rows, most major issues first, in the whole site or in one domain;
- the filter of the rows by path.

The API returns counts per domain, and no tree of domains. `countSeverities`, which counts any severity that
is not major as minor, goes away from the site view.

**The layout stays in the browser.** It arranges the data that the API rated:

- the tabs, built from the domain of each group and its `rank`. The server already merges the domains of the
  system site and of the site, and orders them ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md));
- the switch between "By content" and "By check", the order inside a group, major first, and the checks
  with no issue ([049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md));
- the tab that the panel opens first, the first with a major issue.

Open:

- The business need of the site view: which counts, sorts and filters a contributor uses. It sets the
  fields, the arguments and their paging. The API serves what the site view and the panel showed, and no
  more.
- The state of a row ([045](045-the-api-rates-and-the-browser-presents.md)) as a filter or a sort: the API
  rates it when a row asks, with a walk of the main resource, so a sort on it would walk every main
  resource of the site.
- The counting reads take no lock on the rows of the main resources. On MariaDB, which reads rows that are
  not committed yet, a count read while an audit stores its issues can be off until the next read. The rows of
  a page still read their issues under the lock ([025](025-the-issue-store-is-a-set-of-tables-in-the-jahia-database.md)).
- Past the scale below, the counts would be stored with the audit, or the rating would move to SQL.

## Implemented

- **The query**: `mainResources(siteKey, language, pathContains: String, domain: String, offset: Int, limit: Int)`
  returns a `ContentGovernanceMainResources!`, no longer a list:
  - `rows`: one page of `ContentGovernanceMainResource`, the most major issues first, then the most minor
    issues, then by path. A row asks its `state` itself: the site view sends no request per row.
  - `total`: the rows that match `pathContains`, on every page, for the pagination.
  - `mainResourceCount`, `auditedCount` and `counts`: the main resources of the site that the reader can read,
    those with a stored audit in the language, and their issues by domain, whatever `pathContains`.
  - `pathContains` keeps the rows whose path contains it, trimmed and in any case, as the search field did.
  - `domain` sorts the rows by the issues of one domain of the first level. It keeps every row, so `total`
    does not change with it: the table of a tab lists every main resource, in the order of the tab.
- **The counts**: `counts: [ContentGovernanceCounts]!`, on each row, on `mainResource` and on the page, one
  entry for each domain of the first level that holds an issue: `domain: String!`, `major: Int!`,
  `minor: Int!`. `domain` is the path of the folder of the first level, as the browser keyed its tabs.
- **Every page group has a domain** since [066](066-groups-of-checks-live-in-a-tree-of-module-types.md): the JCR
  refuses a group outside a domain, so the "Other rules" of the first version, counted under the empty string, is
  gone. A site group has no domain, and its issues count nowhere (`DomainCounts`). Null means "every domain" for
  the `domain` argument.
- **The counting strategy**: the API rates the counts in memory over grouped rows, in one pass per request.
  - The JCR query of the main resources of the site lists their uuid and path, in the session of the reader,
    with no sort: the sort is in memory.
  - The store groups their issues by main resource, rule and check (`IssueStore.countIssues`, a `group by`
    over the index on the main resource and the language, 500 uuids at a time), and lists those with a stored
    audit (`findAudited`). No text, target or data leaves the database.
  - `DomainCounts` rates each group as `RatedIssue` rates an issue
    ([022](022-the-api-rates-what-the-core-stored.md)): the severity that the rule gives the check now, and no
    count for a disabled check or a deleted rule. The rows are then filtered, sorted and cut in memory.
  - Only the rows of the page read their audits, their running audits and their issues, under the lock of
    [025](025-the-issue-store-is-a-set-of-tables-in-the-jahia-database.md).
  - A plain SQL count could not rate: the severity and the checks of a rule change without a new audit. The
    grouped rows are few, and the JCR query costs more than their rating. Since
    [064](064-a-numeric-check-holds-a-minor-and-a-major-threshold.md), the issues of a graded check are banded into
    major, minor or hidden in SQL, with one `CASE` branch per graded check, because their severity depends on
    their measure; the other checks are still rated in memory.
- **The bench** (`dev/bench.sh` on Digitall, MariaDB, pages of `dev/make-bench-pages.sh`), the wall time of
  one request:

  | Main resources             | Issues | Counts, no row | First 25 rows, as the site view | Before: every row, 1000 at a time |
  | -------------------------- | ------ | -------------- | ------------------------------- | --------------------------------- |
  | 1,061                      | 5,131  | 0.10 s         | 0.10 s                          | 0.46 s, 5,188 issues sent         |
  | 5,061, 4,000 never audited | 5,131  | —              | 0.27 s                          | not measured                      |
  | 5,061                      | 24,244 | 0.45 s         | 0.44 s                          | not measured                      |

  The first page sorted by a domain, or with a search, costs the same pass: 0.07 s and 0.06 s at 1,061,
  0.27 s and 0.25 s at 5,061. Each page, search and audit pays the pass again.

- **What breaks it**: the time grows with the site, about 90 ms for each 1,000 audited main resources, half
  for the JCR query and half for the grouped count and its rating. A site of 10,000 main resources would wait
  about 0.9 s for each page of the table, and one of 50,000 about 4.5 s. Past about 10,000 main resources, the
  counts would be stored with the audit and the rows listed from the store, so that the JCR is read for the page
  only.
- **The site view** reads one page at a time: the search, debounced by 300 ms, the page and the size of the
  page are the variables of the query, and an audit reads the page again. The summary shows
  `mainResourceCount`, `auditedCount` and the totals of `counts`. The columns of the table are the domains.
  `loadStates`, the query of the state
  of one row, `domainColumns` and `countsByDomain` are gone.
- **The panel** labels its tabs and shows its totals with `mainResource.counts`. `domainTabs` takes the counts
  of the API; the tabs, the sections, the switch, the order inside a group and the default tab stay in the
  browser. `countSeverities` stays for the groups of the panel.
- **No "By rule" list on the site view.** The site view has no switch and no tabs since it split into the
  "Page overview" page, a table with one column for each domain, and the "Site audit" page, the
  issues of the site rules grouped by rule. Nothing in it reads the issues of every main resource, so nothing
  else pages. No view uses the `domain` argument: the site view declined tabs
  ([039](039-the-site-view-is-a-table-of-the-main-resources.md)).

## The original

v1 reads every audit of the site and pages it in the browser (`AuditDashboard.jsx`). It computes the counts
of an audit when it stores it ([009](009-foreign-issues-are-bound-to-an-audit.md)).

## Why

The load of the browser grew with the site, with no bound. `mainResources` takes an offset and a limit, but
it sorts by date of creation and returns no count
([039](039-the-site-view-is-a-table-of-the-main-resources.md)), so the site view could not use them. The
counts and the order existed in one client only.
