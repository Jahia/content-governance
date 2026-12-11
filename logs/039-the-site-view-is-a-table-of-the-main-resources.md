# 039 — The site view is a table of the main resources, not a matrix of the checks

**Status:** accepted (2026-12-10); revised by [046](046-the-api-pages-sorts-and-counts-the-main-resources.md): the API pages, sorts and counts; by
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md): two pages, Page overview and Site audit

## Decision

The "Content governance" page of the Additional accordion
([027](027-the-first-ui-lists-the-issues-of-a-site.md)) becomes the site view, in two sections:

- **Site**, when the site has site rules: the date of the last site audit, its issues grouped by rule, and
  an **Audit the site rules** button in the header, which calls `auditSite`. When a rule could not run,
  the page names it.
- **Pages and main resources**: how many main resources are audited, the count of major and minor issues,
  and the switch of [035](035-issues-group-by-content-or-by-rule-major-first.md).
  - **By content**: a table with one row for each main resource: its name and path, its state
    ([037](037-the-browser-rates-a-main-resource-as-relevant-or-outdated.md)), its counts of major and
    minor issues, the date of its last audit, an **Audit** button and a link that opens it in jContent.
    The rows with the most major issues come first. A row opens to its issues, grouped by rule. A field
    filters the rows by path. The table shows 25 rows a page, or 50 or 100, with the pagination of
    Moonstone.
  - **By rule**: the issues of every main resource, grouped by rule then by check, each with its main
    resource.
- **Audit** on a row runs the main resource audit of that row, foreign rules included, from the site page.
  One audit runs at a time, and the page reads the issues again when it ends
  ([016](016-issues-are-relevant-until-their-inputs-change.md): a contributor starts the audit of one main
  resource at a time).
- The page reads one page of rows at a time: the API filters, sorts and counts them
  ([046](046-the-api-pages-sorts-and-counts-the-main-resources.md)). The page reads the names of those rows.

Declined:

- **The matrix of [016](016-issues-are-relevant-until-their-inputs-change.md)**, one column for each
  enabled check. The rules to port hold about 125 checks, and other modules add more: a column for each is
  wider than any screen, and most cells are empty. The counts of a row and the grouping by rule answer the
  same questions. The matrix stays the model of the API.
- **Paging through the API.** `mainResources` sorted by creation date and returned no count, so a page of
  rows from the API could not show the main resources with the most issues first. [046](046-the-api-pages-sorts-and-counts-the-main-resources.md)
  gave the API the sort and the counts.
- **Auditing every main resource of the site at once.** It would load the browser of the contributor and
  the server, as [016](016-issues-are-relevant-until-their-inputs-change.md) says.

Open:

- The link to jContent reloads the whole application.
- The issues of a row show no name of their content: the page reads the names of the rows only.

## The original

v1 has a Site quality screen for its site rules, with their state, failed, passed or not checked, and a
**Run the site rules** button for a site administrator ([site-quality.md](../../content-governance/docs/site-quality.md)).
Its audit dashboard lists the audits of the pages.

## Why

The first site page listed every issue of the site in one long list, with no state, no count by page and no
action ([027](027-the-first-ui-lists-the-issues-of-a-site.md)). A contributor needs to see which pages to
fix first, whether their issues are still relevant, and to start an audit from there.
