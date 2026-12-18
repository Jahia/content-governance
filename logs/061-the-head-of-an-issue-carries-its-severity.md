# 061 — The head of an issue carries its severity, and its rule is plain text

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md) and
[060](060-an-issue-reads-the-same-in-both-views.md)

## Decision

- **The severity colors the head of an issue.** The top line of an issue
  ([060](060-an-issue-reads-the-same-in-both-views.md)) takes a light background of the color of its severity,
  red for major and yellow for minor, across the width of the card. The colored border on the left of the card
  goes. The body of the card, its message and its markup, keeps the background it has.
- **The domain and the rule are plain text.** In By content, the top line reads "Performance › The page
  downloads only the images…" as text, with no badge around it, cut with an ellipsis when it is too long.
- **The buttons of a group sit at the right.** Under the head of an open group in By content, Edit and Show align
  at the right, as the buttons of an issue do on its top line.
- The text of a colored head keeps the contrast of WCAG AA against its background.

Open:

- The severity of a card rests on its color alone, before and after this change (WCAG 1.4.1, Use of color). v1
  opens the line with an icon for each level. The developer declined an icon on 2026-12-11.

## Implemented (2026-12-11)

- **The head.** `IssueItem` (`issues/IssueList.tsx`) gives the class `headed` to a card that has a top line.
  `.issueHead` takes negative margins as wide as the padding of the card, so its background reaches both edges
  and the top of the card. A major head takes `--moon-color-danger_plain20` and a minor head
  `--moon-color-warning_plain20`, the backgrounds of the count chips of Moonstone. The body of the card keeps
  `--color-gray_light20`.
- **The border.** A headed card has no border on the left. Site audit (`RuleGroups`, with no actions) shows its
  cards with no top line ([060](060-an-issue-reads-the-same-in-both-views.md), Open), so its cards keep the
  border, the only sign of their severity there.
- **The rule.** In By content, the trail "Domain › Rule" is a `Typography` caption, semi-bold, `isNowrap`,
  which cuts it with an ellipsis; its title holds the whole trail. It takes the free width of the line, Show at
  its right.
- **The buttons of a group.** `.groupActions` takes `justify-content: flex-end`: Edit and Show sit at the right
  under the head of an open group. They still stick under the head
  ([050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md)).

Measured on 2026-12-11 on Jahia 8.2.2 and jContent 3.8.2, Digitall About, the panel docked at 560 pixels in a
window of 1,600 pixels:

- **Contrast**, each text of a head against its background, as the browser computes them: `rgb(41, 49, 54)` on
  the major head `rgb(251, 215, 219)` reads 9.98:1, and on the minor head `rgb(255, 241, 204)` 11.79:1. The
  name of a node, the trail of a rule and the labels of Edit and Show all take that color, at 12 pixels. WCAG
  AA asks 4.5:1.
- By content, About: the heads of the 7 major issues are red and the heads of the 13 minor issues yellow, from
  edge to edge of the card. A trail too long for the line, such as "Performance › The page downloads only the
  images, embeds, scripts and fo…", ends with an ellipsis. Edit sits at the right end of the row under the head
  of the group.
- The panel scrolled by 364 pixels inside the open group of About: the head of the group stays at the top of
  the panel, and its Edit button right under it.
- By check, Writing: the same heads, with the node, Edit and Show.
- Digitall home: the note of a hidden element shows under the colored head, on the background of the body.

Added on 2026-12-11: a card spans the full width of its list, from the left edge of the head of its row
(a row of issues, `.checkRow` or `.contentRow`, has no indent, so the line of its rule and the bar of its
buttons start there too), at every level; the type icon and the buttons
center on the text block of the top line (`.place` aligns its items at the center); the card has a radius of
`--moon-radius` (4 px), and the colored head follows it at its top corners. The bar of Edit and Show under the head of an
open group spans the same width, so that its white band and its shadow cover the cards that scroll under it. The rows of By check and of By content share one separator, the color of the `Separator` of
Moonstone (`--color-gray20`), darker than the former `--color-gray_light40`; the last row of a section leaves its
line to the section.

Added on 2026-12-11: what groups an issue reads in bold, the rest of its line at the weight of the head. In By
content, the domains of the top line (`Writing` in `Writing › Say what…`) and the label of the property that starts
the message (`Text` in `Text: Forbidden term…`). In By check, the node of the top line (`Home` in
`Home › Description`). `ruleTrail` returns the domains and the rule apart, and the bundle keeps only the separator
between the property and the message (`issues.fieldSeparator`, `: ` and `:` in French), so no message is parsed
as markup.

## The original

A finding of v1 is a card (`ResultCard`) whose level colors its left border, 4 pixels wide, and opens its title
line with an icon of its own shape for each level, so that the level never rests on its color alone (WCAG
1.4.1).

## Why

- A border of a few pixels on the left told the severity of a card; a colored head tells it at a glance, and
  ties the severity to the line that says where the issue is.
- A badge inside a colored head made a shape in a shape; the head already sets the line apart.
- The buttons of a group at the left and the buttons of an issue at the right read as two different things.
