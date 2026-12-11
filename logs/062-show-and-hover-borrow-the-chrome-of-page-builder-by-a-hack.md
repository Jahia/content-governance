# 062 — Show and hover borrow the chrome of Page Builder, by a hack

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md) and
[051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md): the mark of the panel is dashed,
in the color of the severity of its issue, and the container of a hidden element is gray; revised on
2026-12-11: only the head of a group of By content hovers, an issue hovers what its Show shows without
scrolling, else the node of its group in By content, and a hovered box takes the color of the severity

## Decision

- **Show on a node opens its box in Page Builder.** When Show targets a node, and not an element inside it, the
  panel fakes a click on the element of the node in the frame. Page Builder then shows the box of the node with
  its header bar: the name of the node, its publication status, Edit and the ⋮ menu. A real click in the page,
  or Escape, closes it, as for any box. The panel scrolls the page to the box, which Page Builder does not do.
- **Show falls back to the mark of the panel** when Page Builder does not open the box: the element of the node
  is, or sits inside, a link or a button, text is selected, Page Builder has no box for the node, or the element
  of the node does not show. Show on an element inside a node always draws the mark of the panel: Page Builder
  has boxes for nodes only.
- **The mark of the panel is dashed, as the boxes of Page Builder.** A dashed line of 2 pixels, 2 pixels from the
  element, in the color of the severity of the issue: red for major (`--moon-color-danger`, `#f44053`), yellow
  for minor (`--moon-color-warning`, `#ffbb00`). The Show of a group in By content takes the color of its most
  severe issue. The container that holds a hidden element
  ([051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md)) is gray
  (`--moon-color-gray`, `#7a7f88`), the color Page Builder gives a box that does not show; its note stays.
- **One mark at a time.** Before the panel draws its mark, it closes a box that a Show opened; a box that a Show
  opens removes the mark.
- **Hovering shows what Show shows, without scrolling.** The pointer over the head of a group of By content (its
  title row: the chevron, the icon of the type, the name of the node and the counts) fakes a hover of the element
  of its node: Page Builder draws its dashed outline around the box, in the color of the most severe issue of the
  group. The pointer over an issue, in By check or in an open group of By content, shows what its Show shows: the
  box of its node, hovered the same way in the color of the severity of the issue, or a dashed mark around its
  element, or the gray container of a hidden element. The mark of a hover is its own: it never scrolls the page,
  opens or closes no box, adds no note, and leaving the issue removes it and leaves the mark of a Show. An issue
  with no Show shows nothing in By check. In By content, it hovers the box of the node of its group, in the color
  of its severity: the issue of a forbidden term in a text hovers the box of the text. Leaving the head or the
  issue fakes leaving the element. A check of By check spans several nodes and hovers nothing: Page Builder hovers
  one box at a time. The node of the page has no box: its issues of an element show their mark, the others
  nothing. The box that a Show opened keeps the blue of jContent, and so does a hover with the real mouse in the
  page. Revised on 2026-12-11, after a first implementation: the whole group hovered with its open content, an
  issue hovered only the box of its node, in By check only, an issue of By content with no Show hovered nothing,
  and the outline kept the blue of jContent.
- **This is a hack, and the code says so.** jContent 3.8.2 offers no way for another module to open or hover a
  box of Page Builder: the panel imitates the mouse, and relies on behaviors internal to Page Builder. The fake
  events, and the style that colors a hovered box, live in one file, marked `HACK`, and nowhere else.

Declined:

- **Selecting the node in jContent** (`CM_ADD_SELECTION` through `window.jahia.reduxStore`). While anything is
  selected, Page Builder hides every header bar, and jContent shows its bar of multiple selection.

Open:

- No test runs against the real Page Builder: the project has no suite against a running Jahia. The check on
  jContent 3.8.2 is the only proof, and an upgrade of jContent needs it again. The way out of the hack is an API
  of jContent that opens or hovers the box of a path, to ask its team for.
- The yellow of a minor issue reads weakly on a white page, as the container did in
  [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md).

## Implemented (2026-12-11)

- **One file holds the hack.** `panel/pageBuilderBox.ts` starts with a line `// HACK:` and holds every fake
  event and the style of a hovered box. `openBox(doc, path)` fakes a `click` on
  `[jahiatype="module"][path=…]`, with `detail` 1, cancelable, made by the `MouseEvent` of the frame.
  `closeOpenedBox()` fakes an Escape `keydown` on the document of the frame. `hoverBox(doc, path, color)` fakes
  a `mouseenter`, and `unhoverBox()` a `mouseleave` toward the body of the frame. No other file dispatches an
  event to Page Builder.
- **When Show opens a box.** `show` of `panel/highlight.ts` runs `find` as before. Show targets a node when
  `find` lands on the element of a node itself, `[jahiatype="module"]`, and that element shows: the Show of a
  group, an issue of By check with no element, or an issue whose selectors find nothing in the frame, so that
  `find` falls back to the element of its node. `show` then removes the mark and calls `openBox`. When the box
  opens, it scrolls the element to the middle of the frame, smoothly, and answers `"element"`: no note shows.
  Otherwise, and for an element inside a node, it calls `closeOpenedBox` and draws the mark. A node whose
  element shows nothing marks its container in gray with its note, as in
  [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md), and tries no box.
- **The signal of an open box** is its header bar:
  `#jahia-portal-root header[jahiatype="header"][data-jahia-id="<id of the element>"][data-clicked="true"]`.
  `openBox` reads it before the click, and clicks nothing when the box is already open. After the click, it
  reads it every 16 milliseconds, for up to 300 milliseconds.
- **The click does not bubble.** In Chromium, a fake `click` that bubbles, on an element inside a link, follows
  the link, and one that does not bubble does not. A click that bubbles also reaches the box of a parent when
  the node has no box. Page Builder listens on the element itself, so the click reaches it all the same.
  `openBox` also answers false at once, with no click, for an element in a link or a button, or while text is
  selected in the frame.
- **Escape** goes only when the box that a Show opened is still open: a box that the editor opened since, and
  the selection of jContent, stay. A Show that still waits for its box draws nothing when another Show started
  meanwhile.
- **The mark** is a dashed border of 2 pixels, 2 pixels from the element: `#f44053` for a major issue,
  `#ffbb00` for a minor one, `#7a7f88` for a container. `ShowButton` takes a severity: the severity of its
  issue, and for the Show of a group, `MAJOR` when the group counts a major issue, else `MINOR`.
- **The hover.** `IssueActions.hover(target, severity)` takes what a Show takes, and null to stop. `useHover` of
  `issues/IssueList.tsx` calls it when the pointer enters and leaves, and stops on unmount, which covers a change
  of view or of tab and the closing of the panel. Each `IssueItem` hovers, in both views, what `lineLocators`
  gives: the locators of its Show, else the path of its node when it is not the main resource. In By content, a
  group gathers the issues of one node, so an issue with no Show hovers the node of its group. The `Row` of a
  group of By content hovers from its head only: Moonstone's `Collapsible` passes its props to its root, which
  holds the content, so its `onMouseOver` and `onMouseOut` keep the moves that cross its button. `hover` of
  `highlight.ts` runs `find`: on the element of a node, it calls `hoverBox`; otherwise it draws a mark of its own,
  `#content-governance-hover`, as the mark of Show but with no scroll. `unhover` removes both.
- **The color of a hovered box.** `hoverBox` adds one `style`, `#content-governance-hover-color`, to the head of
  the frame:
  `[data-sel-role="page-builder-box"][data-jahia-path="…"][data-box-hovered="true"]:not([data-box-clicked="true"], [data-box-selected="true"]) > div`
  takes `outline-color: … !important`. `unhoverBox` removes it. An open or selected box keeps the blue of
  jContent.
- **Tests.** `showInPage.test.ts`: the hover of an issue of By content, its Show, else the node of its group, and
  nothing for the page. `highlight.browser.test.ts`: the dashed line of 2 pixels at 2 pixels, the red, the yellow
  and the gray; a node in a link that falls back to the mark and follows no link; the mark of a hover, which does
  not scroll and leaves the mark of Show. `pageBuilderBox.browser.test.ts`, on plain elements in a frame: one
  click with `detail` 1 that does not bubble, made in the realm of the frame; no click on an open box; one Escape;
  no click in a link; false when no box opens; `mouseenter`, then `mouseleave` toward the body; the color of the
  outline of a hovered box, and not of an open one.

Measured on 2026-12-11 in Page Builder, in the Chromium of Playwright, in a window of 1,600 × 1,000 pixels with
the panel docked, which leaves a frame of 636 pixels:

- About, By content: Show of "Vision" opens its box with the header bar "Vision", "Published", Edit and ⋮, the
  middle of the element 0 pixels from the middle of the frame, and no mark. A second Show leaves it open. Show
  of "Leveraging technology…", the last content of the page, scrolls to it and opens its box.
- After a Show, a real click on "Our Story" in the page opens its box and closes the other, and a second real
  click closes it.
- No node with an issue sits in a link or a button on Digitall home or About, and each of the 27 has a box. With
  the element of "Vision" wrapped in a link in the frame, Show draws the red mark, opens no box, and the hash of
  the frame stays empty. With text selected in the page, Show of "banner" draws the mark.
- Home, By check, Accessibility: Show of a major issue of an element, `<a>Expand</a>`, draws
  `dashed 2px rgb(244, 64, 83)`, and of a minor one, the order of the headings, `rgb(255, 187, 0)`. The "more"
  caret of the collapsed menu marks the container of the header, 636 × 92 pixels, in `rgb(122, 127, 136)`, with
  its note. The slide "See Great Movies" and the collapsed paragraph "People are at the heart…" mark their
  container in gray, with the note.
- After Show opened the box of "Leading by Example", Show on an issue of an element inside it closes the box
  and draws the red mark. On About, Show of a forbidden term opens the box of its text, and Show of the caret
  then closes it and draws the gray container.
- Hover: the head of "Leading by Example", which counts a major issue, draws the dashed outline of its box in
  `rgb(244, 64, 83)`, the head of "slider", minor only, in `rgb(255, 187, 0)`. An issue of By check on the text of
  a node draws it in the color of its severity, red or yellow. An issue of an element inside the open group draws
  its own red mark and hovers no box. On About, in By content, an issue with Show draws its red mark, 232 × 29
  pixels, and the issue of the forbidden term "leading", which has no Show, draws the outline of the box of its
  text in `rgb(244, 64, 83)`, and a long sentence of "Our Heritage", minor, in `rgb(255, 187, 0)`. The head of a
  check, and an issue of the page with no Show, in either view, draw nothing. After each leave, no hover and no
  style remain. A real pointer over "People First" in the page draws `rgb(99, 209, 255)`, the blue of jContent,
  and the head of the box that Show opened keeps `solid 2px rgb(99, 209, 255)`.
- The hover of an issue of an element draws its mark, 82 × 42 pixels around "Expand", while the frame stays
  scrolled at 5,075 pixels, with the element out of view, and at 0. The yellow mark of a Show stays through the
  hover and the leave of another issue. When the view changes under the pointer, the mark of the issue goes,
  and the issue that then sits under the pointer draws its own.

The scripts and the screenshots are in `scratchpad/cg2-chrome/` of the Cortex harness, outside this repository.

Differs from the decision:

- The head of a group of a node that shows nothing marks its container in gray, as its Show does: Page Builder
  has no box to show there.

Open:

- `openBox` gives Page Builder 300 milliseconds to show the header bar, where it took one task. A slower Page
  Builder would get the mark instead of its box.
- The panel keeps the box it opened and the element it hovers in variables of the module: one panel at a time.

## What the hack relies on

Read in the source of jContent 3.8.2 on 2026-12-11:

- Page Builder listens to `click`, `mouseenter` and `mouseleave` on the element of each node,
  `[jahiatype="module"][path=…]` (`EditFrame/Box/Box.jsx:139-154`).
- A click opens the box only when its `detail` is 1, and does nothing when its target is, or sits inside, a link
  or a button, or when text is selected (`EditFrame/Boxes/Boxes.jsx:43-47` and `145-190`). A click on the box
  already open closes it. The handler stops the event, so the listener of the document that closes boxes does
  not see it.
- Escape on the document closes the open box and clears the selection (`EditFrame/Boxes/useClearSelection.jsx`).
- A `mouseleave` with no `relatedTarget` clears nothing (`EditFrame/Boxes/Boxes.jsx:103-119`).
- The open box is a state of Page Builder (`EditFrame/EditFrame.jsx:98`): no module can read or set it.
- The hovered box draws `outline: 2px dashed` (`packages/editframe-styles/src/Box.module.scss:46-50`).
- The boxes render in `#jahia-portal-root`, in the body of the frame (`EditFrame/EditFrame.jsx`). The root of a
  box is a `div` with `data-sel-role="page-builder-box"`, `data-jahia-path` (the path of the node),
  `data-jahia-id` (the id of the element of the node), `data-box-hovered`, `data-box-selected` and
  `data-box-clicked` (`EditFrame/Box/Box.jsx:327-336`). Its only child, the inner `div`, carries the outline,
  and Page Builder sets its color inline as the variable `--jcontent-borderColor` (`Box.jsx:337-348`), which
  the outline of a hovered box reads (`Box.module.scss:49`): only an `!important` rule of a style sheet wins
  over it.
- The header bar of an open box is a `header` with `jahiatype="header"`, the `data-jahia-id` of the element and
  `data-clicked="true"` (`Box.jsx:288-305`). Measured on the real Page Builder: it shows one task after the
  click, not during it.
- A hover shows one task after the `mouseenter`, through a `setTimeout` (`EditFrame/Boxes/Boxes.jsx:91-101`).

## The original

v1 marks an element with a solid red outline, `3px solid #e0182d`, 2 pixels from it
(`audit/usePageAudit.js:440-441`). It never uses the boxes of Page Builder.

## Why

- The box of Page Builder is the chrome an editor of jContent knows, and its header bar puts Edit, the status
  and the menu of the node where the editor looks.
- The developer asked for the mark to match the style of jContent: dashed, as Page Builder draws a hovered box,
  in the color of the issue that asked for it.
- Gray is the color Page Builder gives a box that does not show, and red and yellow now tell the severity.
