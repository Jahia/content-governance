# 056 — Counts are standard chips, in their own columns

**Status:** accepted (2026-12-11), not implemented; revises
[035](035-issues-group-by-content-or-by-rule-major-first.md),
[043](043-domains-are-tabs-and-sections.md) and
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md)

## Decision

The counts of issues use the `Chip` of Moonstone, as the totals in the head of the panel already do: `danger`
for major, `warning` for minor. The pill of the prototype, which joins the two counts in one shape
(`CountPill`), goes.

- **A tab** shows two chips after its label, the major count then the minor count. A count of zero shows no
  chip.
- **A row of By check and of By content**, the head of a group, of a section or of a check, shows its chips at
  its right end, in two columns: major, then minor. A count of zero leaves its column empty, so the chips of
  one severity line up down the list, and the names line up at the left. The order of a row becomes the
  chevron, the icon of the type of the node, the name, then the counts.
- **A cell of the table of Site audit**, one for each domain, shows its two chips the same way, in a column
  for each severity.
- Each chip keeps its tooltip ([035](035-issues-group-by-content-or-by-rule-major-first.md)) and a text for
  screen readers, such as "4 major issues", since it shows a number only.

## The original

v1 uses the `Chip` of Moonstone for its counts, such as the orphan and weak links of its GEO panel, set in the
`aside` of a `Collapsible`, at the right of its head.

## Why

- The pill is a component to keep beside Moonstone, and it reads differently from the totals in the head of
  the panel, which are chips.
- In one column, a major count and a minor count look alike once the color is gone, and the names start at
  a different place on each row. Columns let the eye compare one severity down the list.
