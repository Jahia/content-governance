# 051 — Show in the page marks an element, or the container that hides it

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md),
[038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md),
[048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md) and
[050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md); revised by
[060](060-an-issue-reads-the-same-in-both-views.md): the buttons and the note of an issue move to its top line and the line under it; by
[062](062-show-and-hover-borrow-the-chrome-of-page-builder-by-a-hack.md): the mark is dashed in the color of the severity, the container gray, and Show on a node opens its box in Page Builder

## Decision

**Show in the page shows something that the page holds.**

- **An issue** has the button only when it points to an element: it has `editFrameSelector` or `selector`. An
  issue on something missing, such as a page with no `og:image` tag or a content with no translation in German,
  has none, and neither has an issue on a property. Their group shows their content.
- **A group** has the button only for a node other than the main resource: it marks the marker of that node.
  The main resource is the whole page, so its group has none.
- The button of an issue tries `editFrameSelector`, then `selector`, then the marker of its node when the node
  is not the main resource.
- **In By check**, no group head names the node of an issue, so each issue line carries the buttons of its
  node: Edit, and Show in the page for a node other than the main resource, as the head does in By content.
  An issue of an element keeps its own button. In By content, the head carries the buttons of the node. Since
  [060](060-an-issue-reads-the-same-in-both-views.md), the buttons sit at the right of the top line of the issue, which names its node.

**A hidden element marks its container.** When a selector finds the element but the element shows nothing,
because an ancestor does not display it or clips all of it, the panel marks the nearest ancestor that shows,
with a box of another color than the red box of [050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md).
The climb stops before `body` and before the marker of the main resource (`jahiatype="mainmodule"`), so it
never marks the whole page. Next to the button, the panel says: "Not directly visible, but contained within the
highlighted element." Since [060](060-an-issue-reads-the-same-in-both-views.md), the note shows on the line under the line of the button.

**Not found** stays for an element that no selector and no marker finds.

Declined:

- **Opening what hides the element**, such as a collapsed menu. It runs the scripts of the site, and each site
  hides its elements its own way.

## Implemented (2026-12-11)

- **The button of an issue.** `issueLocators` of `issues/showInPage.ts` gives the locators of an issue that
  has `editFrameSelector` or `selector`, with the path of its node only when the node is not the main
  resource, else null, and `IssueItem` shows no button for null. The group keeps its `!isMainResource`.
- **By check.** `CheckTree` passes `nodeButtons` to `IssueItem`, which adds the Edit button of the node of the
  issue, else of the main resource (`pageUuid`), as `groupByContent` does. Its one Show in the page button
  takes `lineLocators`: the locators of the element when the issue has one, else the marker of a node other
  than the main resource, else none.
- **What it marks.** `highlight` returns what it marked, `Marked`: `"element"`, `"container"` or null.
  `find` tries `editFrameSelector`, then `selector`, then the marker. For each, it takes the first match that
  shows, else the nearest ancestor of the first match that shows. The next locator runs only when this one
  gives nothing: no match, or a climb that reached `body`, the main resource or the `head`. So a hidden
  element that `editFrameSelector` finds marks its container, even when `selector` would find another,
  visible element.
- **What shows.** `clippedBox` cuts the box of an element by its ancestors, null when it has no size, when
  `checkVisibility` refuses it, or when they hide all of it. `shownBox` adds what its descendants show when
  the element itself shows nothing: the link of the icon of "How to Use This Demo" on Digitall home is an
  `<a>` of 0 × 0 pixels around a floated `<i>`, and it marks the icon, not its container. The marker of a node
  shows the same way, which replaces its first visible child.
- **The color.** The element keeps its red, `#e0182d`. The container takes the warning color of Moonstone,
  `--moon-color-warning`, `#fb0`, written `#ffbb00`: the frame of Page Builder does not load the variables of
  Moonstone.
- **The note.** `issues.contained`: "Not directly visible, but contained within the highlighted element.",
  in French "Pas directement visible, mais contenu dans l’élément mis en évidence." `issues.notFound` stays for
  null.
- **Tests.** `showInPage.test.ts` for when a line of By content and a line of By check show the button.
  `highlight.browser.test.ts` for the climb, its color, an element that its ancestors clip entirely, an
  element of no size around a floated icon, the stops at `body` and at `mainmodule`, and a later match that
  shows. `editFrame.browser.test.ts` reads the element that `find` returns.

Measured on 2026-12-11 from the panel docked in Page Builder, in a window of 1,600 pixels, which leaves a frame
of 636 pixels:

- Digitall home: of 83 issues, the 53 with a locator show the button, and the 30 others none, such as the
  missing `og:image` tag, the missing translation in German and the length of the meta description. 14 groups
  show the button, and the group of the home none. Since
  [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md), the 5 other companies of the
  carousel add a group each.
- Clicked one by one, the 53 buttons mark 52 elements in red and 1 container: the "more" caret of the collapsed
  menu marks the `div.container` of the header, 636 × 84 pixels, in the warning color, with the note. None
  answers "Not found". "Read More" gets a box of 74 × 25 pixels, as in
  [050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md), and the icon link a box of 65 × 65
  pixels around its icon.
- The group of all-Organic Foods marks the part of its slide that the carousel shows, a box of 30 × 119 pixels.
- Digitall About, By check, Writing: each of the 11 lines shows Edit, and the 9 lines of a content other than
  About show Show in the page. The line of Forbidden term "leading" shows both, and Show in the page marks the
  text "Digitall is a global network…" in red.

The scripts and the screenshots are in `scratchpad/cg2-051/` of the Cortex harness, outside this repository.

Open:

- An element of the `head`, such as the meta tag of the robots check, has no box and no container below the
  body: its button answers "Not found". Not seen on the 2 pages above.
- The warning color reads weakly on a white page: the note, not the color alone, says that the box marks a
  container.

## The original

v1 offers Show in the page on its findings that have a locator, and marks nothing when the element has no box.

## Why

- Since [048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md), each issue with no property passed its
  node to Show in the page. For an issue of the main resource, the panel looked for a `jahiatype="module"`
  marker, but Page Builder marks the main resource with `jahiatype="mainmodule"`: a missing `og:image` tag or
  a missing translation offered the button and answered "Not found in Page Builder".
- Show in the page needs the docked panel, which narrows Page Builder. On Digitall, the panel of 560 pixels
  leaves a frame of about 640 pixels, under the breakpoint of 992 pixels of its header (`header-v8.css`), so
  the top menu collapses behind its menu button. Its links, such as the "more" caret that an axe issue points
  to, have no box, and the panel answered "Not found" although the selector found the right element. A window
  narrower than about 1,960 pixels shows the problem.
