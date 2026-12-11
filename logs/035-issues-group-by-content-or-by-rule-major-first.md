# 035 — Issues group by content or by rule, major issues first

**Status:** accepted (2026-12-10), revised on 2026-12-10, and by [049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md): by content groups by node, by rule is by check; by
[051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md): only an issue of an element shows in the page, and a line of By check carries the buttons of its node;
revised on 2026-12-11: the icon of the type of a node in the head of a group and before its name on a line;
by [056](056-counts-are-standard-chips-in-their-own-columns.md): the counts are chips at the right of a row;
by [059](059-by-content-can-follow-the-order-of-the-page.md): By content can follow the order of the page; by [060](060-an-issue-reads-the-same-in-both-views.md): an issue names its node or its rule on its
top line, and Show is short

## Decision

- The panel and the site page group the issues in one of two ways, and a switch with two tabs, **By
  content** and **By rule**, changes it (constraint 12 of `prompt.md`). The browser keeps the last choice
  of the contributor, in `localStorage`, for both screens. **By content** is the default.
- **By content**, in the panel: one group for each target of the main resource, that is one property of
  one content, one content, or the main resource itself
  ([007](007-issues-trace-back-to-content.md)). The issues of every rule on one field show together, such
  as a regexp rule and the meta description rule on `jcr:description`. The title of a group is the label
  of the field and the name of the content, and each issue shows its severity, its check and its rule.
  An issue of a foreign rule, which points to an element of the rendered page, falls in the group of the
  main resource, "Home (rendered page)". Since 2026-12-11, the head of a group shows the icon of the type of
  its node between its counts and its name
  ([049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md)). Since [056](056-counts-are-standard-chips-in-their-own-columns.md), the counts
  are chips at the right of the head. Since [060](060-an-issue-reads-the-same-in-both-views.md), the label of the property starts the message of an
  issue, as in "Body: …".
- **By content**, on the site page: one row for each main resource
  ([039](039-the-site-view-is-a-table-of-the-main-resources.md)).
- **By rule**: one group for each rule, then one for each check, as in
  [027](027-the-first-ui-lists-the-issues-of-a-site.md). On the site page, each issue also shows its main
  resource. Since 2026-12-11, a line that names a node other than its main resource shows the icon of the
  type of the node before its name. Since [060](060-an-issue-reads-the-same-in-both-views.md), each line of the panel names its node on its top line,
  the main resource included, with the icon of its type.
- **Major first.** A rule with a major issue comes before a rule with minor issues only, then the order of
  `rules(siteKey)`. In a rule, the major checks come first, then the checks with the most issues. A group
  by content with the most major issues, then the most minor issues, comes first. Since [059](059-by-content-can-follow-the-order-of-the-page.md), the
  checkbox "Preserve page order" sorts the groups by the order of the page instead. Each group shows its
  count of major and minor issues, and the panel shows the totals.
- A group lists 5 issues and folds the rest under "Show N more issues", so a check with many issues on one
  page, such as color contrast, does not hide the next groups.
- A severity that the UI does not know counts as minor and shows its id.
- On the site page, issues of one check with the same message at the same place show as one line, such
  as "… (×4)". Only a selector tells them apart, and the site page cannot show an element in the page. The
  panel keeps one line per issue, each with its markup, and its "Show in the page" button when it points to an
  element, or in By check to a node other than the main resource
  ([051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md)). Since [060](060-an-issue-reads-the-same-in-both-views.md), the
  button reads "Show", and "Show in the page" is its accessible name.
- An issue message that repeats the label of its check is hidden when the line has a title or markup,
  as axe-core messages do.
- A severity chip names what the severity means in a tooltip: "Major: must be fixed", "Minor: nice to
  fix", the wording of the severity choice list.
- A site with no rule shows where rules come from, a rule of the system site or a rule in the content
  folders of the site, and links to the content folders.

Declined:

- **One list with filters on severity, rule and domain.** Two groupings answer the two questions of a
  contributor, "what is wrong on this content" and "where does this rule fail", with less code. A filter
  stays open.
- **Grouping by domain.** The domains are folders of rules ([005](005-the-tree-is-the-layout.md)), and
  `rules(siteKey)` does not return the folder of a rule yet.

Open:

- The site page does not group by domain, and no filter on severity exists.
- A content shared by reference in two main resources makes two groups, one in each main resource.

## Revision

[043](043-domains-are-tabs-and-sections.md) groups both screens by domain: one tab for each domain, and
inside a tab the switch "By content" and "By rule". "By rule" shows one section for each sub-folder of the
domain. The site page groups by domain too. Grouping by domain is no longer declined, and
`rules(siteKey)` returns the domain of each rule.

## The original

The v1 panel has one tab per domain, such as Page quality, and one section per subdomain, such as
Accessibility. Each section lists one card per rule that fails, its occurrences folded under "Findings
(N)", and a "Fix first" line lists the serious findings of every tab. It has no grouping by content.

## Why

Constraint 12 asks for a switch between the issues of one content and the issues of one rule. A
contributor who edits a page fixes one content at a time, and a contributor who owns a rule looks for where
it fails. The major issues are the ones the contributor must fix
([010](010-severity-never-blocks.md)), so they come first in both groupings.
