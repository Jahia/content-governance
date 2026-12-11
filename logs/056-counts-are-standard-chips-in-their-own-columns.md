# 056 — Counts are standard chips, in their own columns

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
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
- **A cell of the table of Page overview** ([049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md)), one for each domain, shows its two chips the same way, in a column
  for each severity.
- Each chip keeps its tooltip ([035](035-issues-group-by-content-or-by-rule-major-first.md)) and a text for
  screen readers, such as "4 major issues", since it shows a number only.

## Implemented (2026-12-11)

- **The chip.** `CountChip` (`IssueList.tsx`) is a `Chip` of Moonstone, `danger` or `warning`, and its label is
  the count only. Its tooltip is the meaning of the severity, `issues.severityHelp`: "Major: must be fixed" and
  "Minor: nice to fix", in French "Majeure : à corriger" and "Mineure : à corriger si possible", the wording of
  `severity.properties`. Before, no chip showed the tooltip of
  [035](035-issues-group-by-content-or-by-rule-major-first.md). The totals in the head of the panel and of Page
  overview (`SeverityCounts`) keep their words, such as "29 major", and take the same tooltip.
- **The text for screen readers.** The chips are hidden from screen readers, and a hidden text reads the counts,
  `issues.spoken`: "4 major issues, 1 minor issue", in French "4 problèmes majeurs, 1 problème mineur".
- **A tab.** `TabItem` takes a string label, so the chips go in its icon slot, moved after the label. Its
  `aria-label` reads "Accessibility, 17 major issues, 4 minor issues".
- **The columns.** `CountColumns` shows two slots, major then minor, each 40 pixels wide, and a chip at the
  right of its slot. A count of zero leaves its slot empty. A chip of 3 digits is 37.6 pixels wide. In a row,
  the name takes the rest of the width, aligned at the left, so the slots sit at the right end. A section
  indents its rows at the left only, so the slots of every level line up. The slots reset the letter spacing of
  the head of a section, so a chip has the same width on every row. The hidden text follows the name after a
  comma: Chrome names the head of a group "About, 7 major issues, 12 minor issues".
- **The table.** The table of the main resources, on the page Page overview (`MainResourceTable`), shows
  `CountColumns` in each cell of a domain, with the hidden text "2 major issues, 7 minor issues". `CountPill`,
  `countsText` and their styles are gone.
- **The head of a group** keeps the 40-pixel title row of
  [050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md): a chip is 16 pixels high.

Verified on 2026-12-11 in jContent, with the panel docked at 560 pixels, on Digitall home and About after an
audit from the panel. On the 20 and 8 groups of By content, and on every row of the 4 tabs of By check, the
major slots start at one position, and so do the minor slots. The names start at one position for each level.
Rows with major issues only, such as "Latest Press Releases", minor issues only, such as "slider", and both,
such as "Home", showed. The seeded rules have no section, so for the test the rules axe and rich text of the
system site moved into two folders of Accessibility, "Rendered page" and "Rich texts". The slots of the
sections and of their checks lined up with the others, then the rules moved back to their place and order.
The head of an open group stuck at the top of the panel, 40 pixels high, with its two chips. On Page overview,
the slots of each domain lined up on Home, About and Corporate Responsibility.

Open:

- In the table, the header of a domain is aligned at the left and a chip at the right of its slot: a chip of
  one digit starts 17 pixels to the right of its header.
- The tooltips copy the wording of the severity choice list into the messages of the browser, `en.json` and
  `fr.json`: a change in `severity.properties` does not reach them.

## The original

v1 uses the `Chip` of Moonstone for its counts, such as the orphan and weak links of its GEO panel, set in the
`aside` of its own `Card` component, at the right of its head. The `Collapsible` of Moonstone 2.21 has no such
slot.

## Why

- The pill is a component to keep beside Moonstone, and it reads differently from the totals in the head of
  the panel, which are chips.
- In one column, a major count and a minor count look alike once the color is gone, and the names start at
  a different place on each row. Columns let the eye compare one severity down the list.
