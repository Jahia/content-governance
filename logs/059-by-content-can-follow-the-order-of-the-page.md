# 059 — By content can follow the order of the page

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md); revised (2026-12-16): the group of the main
resource is found by uuid, not by path

## Decision

- **A checkbox, "Preserve page order"**, in By content, where "Show checks with no issue" sits in By check, and
  kept the same way. Checked, the groups follow the order of the nodes in the page instead of the major issues
  first ([049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md)).
- **The order is the order of the markers.** `pageOrder(doc)` lists the paths of the markers
  `[jahiatype="module"]` of a document in document order, the first time each path appears. That is the order of
  their start tags in the HTML, and a list comes before its children.
- **The document** is the frame of Page Builder when it shows this main resource in this language, as Show in
  the page checks ([038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md)): no request. Otherwise
  the panel fetches the edit frame once, as an audit does, and keeps it while it stays open.
- **The sort.** The group of the main resource comes first: its own issues, and the issues of an element that
  found no other node ([053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md)). Then the group
  of each node, by the place of its path in the order. A node with no marker comes last, in the order of the
  major issues first.

Declined:

- **The offset of the first byte of the node**, recorded when an issue of an element finds its node. It gives the
  same order as the markers, but only to the nodes of the issues of an element: a node with server issues only,
  such as a rich text with long sentences, would have none.
- **The position on the screen.** It follows CSS where the source does not, but columns and hidden elements
  scramble it.

Open:

- The order is the order of the source: CSS such as `order`, `row-reverse` or an absolute position can show the
  nodes in another order.
- A content shown through a reference may carry the marker of the reference, not its own path: it then falls
  among the nodes with no marker.

## Implemented (2026-12-11)

- **The order.** `pageOrder` (`panel/editFrame.ts`) lists the `path` of each `[jahiatype="module"]` that starts
  with `/`, once: a placeholder, `path="*"`, has none.
- **The document.** `usePageOrder` (`panel/usePageOrder.ts`) takes the frame of Page Builder from
  `editFrameDocument`, the check of Show in the page. Otherwise `fetchPageOrder` reads the edit frame at
  `editFrameUrl`, which the audit uses too, and parses it without running its scripts. The panel keeps the
  promise: jContent mounts a new panel for each main resource and language, so one fetch serves a panel. A
  failed fetch leaves the groups in their order, the main resource first, and the next check tries again.
- **The sort.** `inPageOrder` (`issues/groupIssues.ts`) sorts the groups of `groupByContent` by a place: first
  the group whose node has the path of the main resource, then the index of the path of the node in the order,
  then the end. The sort is stable, so the nodes with no marker keep the order of the major issues first.
- **The checkbox.** "Preserve page order", in French "Conserver l’ordre de la page" (`issues.pageOrder`), in
  the row of the options of By content. The panel keeps it in its state, as "Show checks with no issue": it
  is clear when the panel opens.
- **Tests.** `editFrame.browser.test.ts`: `pageOrder` on a small marked document, with a list before its
  children, a path that comes back and a placeholder; `fetchPageOrder` asks for the edit frame of the main
  resource in its language. `groupIssues.test.ts`: `inPageOrder` on 7 groups, one of them out of the page and
  one with no label, and with no order.

Measured on 2026-12-11 on Jahia 8.2.2 and jContent 3.8.2, from the panel docked at 560 pixels in a window of
1,600 pixels, after an audit from the panel. The order of the groups was compared with the order of the
markers of the edit frame:

| Page                     | Groups | In the order of the page | Groups with no marker | Fetches of the edit frame |
| ------------------------ | ------ | ------------------------ | --------------------- | ------------------------- |
| Digitall home            | 20     | yes                      | 0                     | 0                         |
| Digitall About           | 8      | yes                      | 0                     | 0                         |
| Corporate Responsibility | 8      | yes                      | 0                     | 0                         |
| Luxe home                | 7      | yes                      | 0                     | 0                         |
| About, List view         | 8      | yes                      | 0                     | 1                         |

- Digitall home reads Home, slider, See Great Movies, the two rich texts, the three highlights, Events,
  Latest Press Releases, Global Presence, Our Companies, the six companies of the carousel, then How to Use
  This Demo, as the page shows them. Unchecked, the groups read Home, then the rich text with 3 major issues.
- In the List view of jContent, Page Builder shows no frame: checked, unchecked and checked again, the box
  fetched the edit frame once, and gave the order that Page Builder gives.

The scripts and the screenshots are in `scratchpad/cg2-059/` of the Cortex harness, outside this repository.

Open:

- The order follows Page Builder at each read of the issues and at each check of the box, not when the
  contributor moves a content in Page Builder.

## The original

v1 ranks the findings of its drawer by severity (`rankFindings`). It reads the markers of the frame of Page
Builder in document order (`collectRenderedPaths`), but to learn which contents a page renders, such as a header
stored on the home page, not to order its findings.

## Why

A contributor reads and fixes a page from top to bottom. The order of the major issues first serves triage; the
order of the page serves the pass of a contributor through their page.
