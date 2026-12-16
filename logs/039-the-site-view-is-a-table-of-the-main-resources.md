# 039 — The site view is two pages: Page overview and Site audit

**Status:** accepted (2026-12-10); revised by [046](046-the-api-pages-sorts-and-counts-the-main-resources.md): the
API pages, sorts and counts; by [056](056-counts-are-standard-chips-in-their-own-columns.md): the counts are chips;
merges the site view of 049 and the place of 027 (2026-12-16)

## Decision

The site view is two pages of jContent, in its **Additional** accordion, under a parent entry "Content governance",
as the SEO module does. Each opens on the site and the content language that jContent has selected.

**Page overview** (`contentGovernance/pages`): a table with one row for each main resource of the site.

- A row shows its name and path, its state ([016](016-issues-are-relevant-until-their-inputs-change.md)), its
  counts of major and minor issues in one column for each domain, as chips
  ([056](056-counts-are-standard-chips-in-their-own-columns.md)), the date of its last audit, short, such as
  12/10/26, 5:17 PM, an **Audit** button and a link that opens it in jContent. A row does not open.
- Above the table, the page shows how many main resources are audited and the totals of major and minor issues.
- The rows with the most major issues come first. A field filters the rows by path. The table shows 25 rows a
  page, or 50 or 100, with the pagination of Moonstone. The API filters, sorts, pages and counts the rows
  ([046](046-the-api-pages-sorts-and-counts-the-main-resources.md)).
- **Audit** on a row runs the main resource audit of that row, foreign groups included
  ([038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md)). One audit runs at a time, and the page
  reads the rows again when it ends. A contributor starts the audit of one main resource at a time
  ([016](016-issues-are-relevant-until-their-inputs-change.md)).

**Site audit** (`contentGovernance/site`): the **Audit the site** button, which calls `auditSite`, the date of the
last site audit ([026](026-the-site-view-reads-the-stored-site-audit.md)), and the issues of every site group,
grouped by group, then by check, with no tabs.

- When a group could not run, the page names it.
- Issues of one check with the same message at the same place show as one line, such as "… (×4)". Only a selector
  tells them apart, and the page cannot show an element in the page.
- A line keeps the node and the property of its issue under its message, and its card keeps the border of its
  severity ([060](060-an-issue-reads-the-same-in-both-views.md),
  [061](061-the-head-of-an-issue-carries-its-severity.md)).

Declined:

- **The matrix of the checks**, one column for each enabled check. The groups hold about 130 checks, and other
  modules add more: a column for each is wider than any screen, and most cells are empty. The counts of a row by
  domain answer the same questions.
- **Tabs on the site view.** The columns of the domains show the counts of every domain at once.
- **Auditing every main resource of the site at once.** It would load the browser of the contributor and the
  server ([016](016-issues-are-relevant-until-their-inputs-change.md)).
- **A page of the administration of the site.** A contributor works in jContent, and the Additional accordion of
  jContent already follows the selected site and language.

Open:

- The link to jContent reloads the whole application.

## The original

v1 has a Site quality screen for its site rules, with their state, failed, passed or not checked, and a
**Run the site rules** button for a site administrator ([site-quality.md](../../content-governance/docs/site-quality.md)).
Its audit dashboard lists the audits of the pages.

The first site page of v2 listed every issue of the site in one long list, grouped by rule, then by check, with no
state, no count by page and no action. The next one held the site rules and a table with the switch of the panel,
on one page.

## Why

A contributor needs to see which pages to fix first, whether their issues are still relevant, and to start an
audit from there. The site view answers two questions apart, which pages to fix and what the site groups found,
so each gets its own page.
