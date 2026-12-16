# 049 — The panel lists the issues By content, one group per node, or By check, one tab per domain

**Status:** accepted (2026-12-10), implemented (2026-12-10), logged on 2026-12-11; revised by
[050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md): the head of an open group sticks;
revised on 2026-12-11: the icon of the type of a node, the label of Expand all, and the line of the options above
the tabs; by [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md): only an issue of an
element shows in the page, and a line of By check carries the buttons of its node; by
[056](056-counts-are-standard-chips-in-their-own-columns.md): the counts are chips at the right of a row; by
[057](057-the-panel-reads-quietly.md): the tabs on one line that scrolls; by
[059](059-by-content-can-follow-the-order-of-the-page.md): the order of the page in By content; by
[060](060-an-issue-reads-the-same-in-both-views.md): the top line of an issue; by
[061](061-the-head-of-an-issue-carries-its-severity.md): the rule as plain text, the buttons of a group at the
right; merges 035 and the tabs of 043 (2026-12-16); the site view moved to
[039](039-the-site-view-is-a-table-of-the-main-resources.md) (2026-12-16)

## Decision

**Two views.** The panel groups the issues in one of two ways, and a switch of two `ButtonToggle`s of Moonstone,
**By content** and **By check**, changes it (constraint 12 of `prompt.md`). The browser keeps the last choice of
the contributor in `localStorage`. **By content** is the default. A stored choice of "By rule" reads as By content
once.

**By content.**

- By content has no tabs: one group for each node, whatever its property. The title, the description and the
  rendered page of a page fall in one group. An issue of an element falls in the group of the node that the edit
  frame gives it ([048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)).
- The head of a group shows the icon of the primary type of its node, its name, then its counts as chips at the
  right ([056](056-counts-are-standard-chips-in-their-own-columns.md)).
- An open group shows one Edit button above its issues, and Show for a content inside the page, at the right
  ([061](061-the-head-of-an-issue-carries-its-severity.md)). Edit opens Content Editor in the language of the
  target of an issue, such as a missing translation, or in the language of jContent. The Edit of a group opens
  the language that all its issues point to, and the language of jContent when they disagree (2026-12-16).
- The Edit and Show buttons of an issue show while its card is hovered or holds the focus, over the end of its
  head, so the name of the node uses the whole width the rest of the time. A screen without hover shows them
  always, beside the name (2026-12-16).
- Each issue shows the domain and the title of its group, such as "SEO & GEO › SEO metadata and tags", on a head
  colored by its severity ([061](061-the-head-of-an-issue-carries-its-severity.md)), then its message. The label of
  the property starts the message, as in "Body: …" ([060](060-an-issue-reads-the-same-in-both-views.md)). The name
  of the check is gone: the message says it.
- The checkbox "Preserve page order" sorts the groups by the order of the page
  ([059](059-by-content-can-follow-the-order-of-the-page.md)).

**By check.**

- By check lists one group for each group of checks, then one for each check. Each line names the node of its
  issue on its top line, with the icon of its type and its buttons
  ([060](060-an-issue-reads-the-same-in-both-views.md)).
- The domains are the tabs of By check ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)). A tab shows
  its title and two chips, the major count then the minor count
  ([056](056-counts-are-standard-chips-in-their-own-columns.md)). The tabs stay on one line that scrolls
  sideways ([057](057-the-panel-reads-quietly.md)), sticky at the top of the panel.
- The panel always opens the first tab (2026-12-16), as the domains are ordered, whatever its issues. The
  choice of the contributor lasts until the panel or the page closes.
- The checkbox "Show checks with no issue" shows the checks that pass.

**In both views.**

- **Major first.** A group with a major issue comes before a group with minor issues only, then the order of the
  groups. In a group, the major checks come first, then the checks with the most issues. A group by content with
  the most major issues, then the most minor issues, comes first. Each group shows its count of major and minor
  issues, and the panel shows the totals.
- A severity that the UI does not know counts as minor and shows its id.
- An issue message that repeats the label of its check is hidden when the line has a title or markup, as axe-core
  messages do.
- The panel keeps one line per issue, each with its markup and its Show
  ([051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md)).
- A group lists all its issues. The fold of the first versions, 5 issues and "Show N more issues", is dropped on
  purpose: the head of an open group sticks
  ([050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md)), so a long group no longer hides
  where the next one starts.
- The panel lists the groups of main resources only. The site groups have their own page, Site audit
  ([039](039-the-site-view-is-a-table-of-the-main-resources.md)): on a page, their checks would read as passing.
- When one row only holds issues, a group in By content or a check in By check, it opens on its own, whether or not
  the checks with no issue show.
- The button over the rows reads "Expand all" only when every row that shows is closed, and "Collapse all"
  otherwise, and a click does what it reads. A row inside a closed section does not show.
- The line of the options, the checkbox and that button, sits right under the toolbar in both views, above the
  tabs of By check: it keeps its place when the view changes, and scrolls away.
- A site with no group shows where groups come from, a group of the system site or a group of the site, and links
  to the content folders.

Declined:

- **One list with filters on severity, group and domain.** Two groupings answer the two questions of a
  contributor, "what is wrong on this content" and "where does this group fail", with less code.
- **An "All" tab.** The panel shows the totals above the tabs, and a tab is one click away.
- **Keeping the selected tab in the browser.** A tab that the contributor chose on one page has no meaning on the
  next one, whose major issues sit elsewhere.
- **Tabs in By content.** A tab by content would repeat a content in each tab of its groups.

Open:

- No filter on severity exists.
- A content shared by reference in two main resources makes two groups, one in each main resource.

## Revision (2026-12-11)

**The icon of the type.** It is the icon of the primary type, the one that jContent shows beside a content
in its lists (`NodeIcon`); a page shows the icon of `jnt:page` too. `ContentGovernanceNodes`, which already
reads the names of the nodes of the issues, reads `primaryNodeType { icon }` too, so the icon adds no request
([052](052-an-audit-spares-the-exchanges-with-the-server.md)). The API gives the path of the icon with the
context path already, such as `/modules/assets/icons/jnt_page`, and without its extension: the browser adds
`.png`, as jContent does, and no context path. The icon is 16 by 16 pixels, as in jContent, and decorative,
`alt=""`, since the name follows. The name stays `displayName(language)`. Site audit shows the icon too, when a
line names a node other than its main resource.

**Expand all.** Before, the button read "Collapse all" only when every row was open: with one group open of
twenty, it read "Expand all". `treeKeys` of `domains.ts` lists the rows that show, none under a closed
section, and the button reads "Expand all" when all of them are closed.

Verified on 2026-12-11 in jContent, on Digitall home and About: an icon loaded, 16 by 16 pixels, for each of
the 20 and 8 groups of By content, and on the 16 and 9 lines of By check that name a node. The button read
"Expand all" with every group closed, "Collapse all" with one open and with all open; a click on "Collapse
all" closed all 20 groups, and a click on "Expand all" opened them.

## The original

The v1 panel has one tab per domain, such as Page quality, and one section per subdomain, such as Accessibility.
Each section lists one card per rule that fails, its occurrences folded under "Findings (N)", and a "Fix first"
line lists the serious findings of every tab. It has no grouping by content.

The first panel of v2 grouped By content by target, one group for each property of a content, and By rule by rule
then check, inside one tab per domain and one section per sub-folder.

## Why

Constraint 12 asks for a switch between the issues of one content and the issues of one group. A contributor who
edits a page fixes one content at a time, and a contributor who owns a group looks for where it fails. The major
issues are the ones the contributor must fix ([010](010-severity-never-blocks.md)), so they come first in both
groupings.

A group by property made two groups for two fields of one content, and their two Edit buttons opened the same
form. The contributor fixes a content, not a field, so a group is a node. The developer, on 2026-12-10:
"By content drops the tabs: direct list of groups of issues. [...] Instead, group by node." By rule became By
check, which is what it lists. The domains name where a check belongs: "Elements must meet minimum color contrast
ratio thresholds · Accessibility" named the check, and nothing said which domain it belonged to.
