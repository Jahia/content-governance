# 049 — By content groups by node, and the site view is two pages

**Status:** accepted (2026-12-10), implemented (2026-12-10), logged on 2026-12-11; revises
[035](035-issues-group-by-content-or-by-rule-major-first.md),
[039](039-the-site-view-is-a-table-of-the-main-resources.md) and
[043](043-domains-are-tabs-and-sections.md); revised by
[050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md): the head of an open group sticks;
revised on 2026-12-11: the icon of the type of a node, the label of Expand all, and the line of the options
above the tabs; by
[056](056-counts-are-standard-chips-in-their-own-columns.md): the counts are chips at the right of a row; by
[059](059-by-content-can-follow-the-order-of-the-page.md): the order of the page in By content; by
[060](060-an-issue-reads-the-same-in-both-views.md): the top line of an issue; by
[061](061-the-head-of-an-issue-carries-its-severity.md): the rule as plain text, the buttons of a group at the right

## Decision

**The panel.**

- **By content** has no tabs: one group for each node, whatever its property. The title, the description and
  the rendered page of a page fall in one group. Since [059](059-by-content-can-follow-the-order-of-the-page.md), the checkbox "Preserve page order" sorts
  the groups by the order of the page.
- Since 2026-12-11, the head of a group shows its counts, the icon of the primary type of its node, then the
  name of the node. Since [056](056-counts-are-standard-chips-in-their-own-columns.md), the icon, the name, then the counts as chips at the right.
- An open group shows one Edit button above its issues, and "Show in the page" for a content inside the page.
  Since [060](060-an-issue-reads-the-same-in-both-views.md), the button reads "Show". Since [061](061-the-head-of-an-issue-carries-its-severity.md), the
  buttons sit at the right.
- The panel lists the rules of main resources only. The site rules have their own page, Site audit: on a page,
  their checks would read as passing.
- When one row only holds issues, a group in By content or a check in By check, it opens on its own, whether
  or not the checks with no issue show.
- Since 2026-12-11, the button over the rows reads "Expand all" only when every row that shows is closed, and
  "Collapse all" otherwise, and a click does what it reads. A row inside a closed section does not show.
- Since 2026-12-11, the line of the options, the checkbox and that button, sits above the tabs of By check,
  right under the toolbar, as it does in By content, where no tabs show: it keeps its place when the view
  changes. The tabs stay sticky at the top of the panel; the line of the options scrolls away.
- Each issue shows a badge with the domains and the title of its rule, such as "SEO & GEO › Title and meta
  description", then the property if any, then its message. The name of the check is gone: the message says
  it. Since [060](060-an-issue-reads-the-same-in-both-views.md), the badge stands on the top line of the issue, with Show at its right, and the label of
  the property starts the message, as in "Body: …". Since [061](061-the-head-of-an-issue-carries-its-severity.md), the domains and the rule are plain
  text, cut with an ellipsis, on a head colored by the severity.
- Since 2026-12-11, in By check, a line that names the node of its issue shows the icon of the primary type
  of the node before its name. A line of the main resource names no node, so it shows no icon. Since
  [060](060-an-issue-reads-the-same-in-both-views.md), every line names its node on its top line, the main resource with the icon of its type.
- **By rule** becomes **By check**, which is what it lists. The domain tabs and their sections of
  [043](043-domains-are-tabs-and-sections.md) stay in By check only.
- The switch is two `ButtonToggle`s of Moonstone. A stored choice of "By rule" reads as By content once.

**The site view** becomes two pages of jContent, under a parent entry "Content governance", as the SEO module
does:

- **Page overview** (`contentGovernance/pages`): the table of the main resources of
  [039](039-the-site-view-is-a-table-of-the-main-resources.md), with one column for each domain of the first
  level, and an "Other rules" column only when an issue has no domain. A row does not open, and the date of
  the last audit is short, such as 12/10/26, 5:17 PM. It has no tabs and no By rule view.
- **Site audit** (`contentGovernance/site`): the Audit the site rules button, the last site audit, and the
  issues of every site rule, grouped by rule, with no tabs.

Declined:

- **Tabs on the site view.** The columns of the domains show the counts of every domain at once.

## Revision (2026-12-11)

**The icon of the type.** It is the icon of the primary type, the one that jContent shows beside a content
in its lists (`NodeIcon`); a page shows the icon of `jnt:page` too. `ContentGovernanceNodes`, which already
reads the names of the nodes of the issues, reads `primaryNodeType { icon }` too, so the icon adds no request
([052](052-an-audit-spares-the-exchanges-with-the-server.md)). The API gives the path of the icon with the
context path already, such as `/modules/assets/icons/jnt_page`, and without its extension: the browser adds
`.png`, as jContent does, and no context path. The icon is 16 by 16 pixels, as in jContent, and decorative,
`alt=""`, since the name follows. The name stays `displayName(language)`. The site page shows the icon too,
when a line names a node other than its main resource.

**Expand all.** Before, the button read "Collapse all" only when every row was open: with one group open of
twenty, it read "Expand all". `treeKeys` of `domains.ts` lists the rows that show, none under a closed
section, and the button reads "Expand all" when all of them are closed.

Verified on 2026-12-11 in jContent, on Digitall home and About: an icon loaded, 16 by 16 pixels, for each of
the 20 and 8 groups of By content, and on the 16 and 9 lines of By check that name a node. The button read
"Expand all" with every group closed, "Collapse all" with one open and with all open; a click on "Collapse
all" closed all 20 groups, and a click on "Expand all" opened them. No domain of Digitall has a section, so a
closed section over an open check is verified by the unit test of `treeKeys` only.

## The original

The v1 panel has one tab per domain and one card per failing rule, and no grouping by content. v1 has a Site
quality screen for its site rules, apart from its audit dashboard.

## Why

A group by property made two groups for two fields of one content, and their two Edit buttons opened the same
form. The contributor fixes a content, not a field, so a group is a node. The developer, on 2026-12-10:
"By content drops the tabs: direct list of groups of issues. [...] Instead, group by node." The site view
answers two questions apart, which pages to fix and what the site rules found, so each gets its own page.
