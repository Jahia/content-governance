# 050 — The markup of an issue is short, and a box marks its element

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md) and
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md); revised by
[051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md): a hidden element marks its container; by
[053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md): a logo of the carousel marks its own element; by
[060](060-an-issue-reads-the-same-in-both-views.md): Show in the page reads "Show"; by
[062](062-show-and-hover-borrow-the-chrome-of-page-builder-by-a-hack.md): the box is a dashed line in the color of the severity

## Decision

**The browser builds the markup of an issue.** For each foreign issue of an element, the `html` data is the
element of the preview, not the `node.html` of axe:

- The start tag keeps its attributes, for the tooltip: each value is cut at 80 characters, and the tag stops
  past 400 characters with ` …`.
- The content follows, its tags without attributes, without comments and without the code of `script`,
  `style`, `noscript` and `template`, its whitespace collapsed as a browser renders it.
- Past 48 characters of what the panel shows, the content is cut with `…`: before a tag that the bound
  splits, else at the last space of a word that it splits. No end tag follows the cut.
- The whole stays far under the 2,000 characters of the server.

The panel shows it without the attributes, on one line: `<h3 class="lead"><span>Digitall is a global network
of…` reads `<h3><span>Digitall is a global network of…`, and the tooltip shows the stored value.

axe-core 4.14.1 keeps the whole `outerHTML` up to 300 characters, else the start tag alone
(`getTruncatedElementSource`): a heading of Digitall home read `<h3 class="lead">`. The markup of axe stays
when the selector finds no element, and for an element of a shadow tree, whose element is its host.

**The panel reads each markup on one line.** `compactHtml` collapses the whitespace: one space between words,
none after a start tag or before an end tag. An issue stored before reads `<a>Upcoming</a>`, not `<a>`, a
newline and a long indent, then `Upcoming</a>`.

**heading-order shows the heading before.** For an issue of the axe check `heading-order`, the data key
`previous` holds the markup of the heading before, in the same form, and the panel shows `previous → html`:
`<h1><span>We are a global network of leading… → <h3><span>Digitall is a global network of…`. The heading
before is the related node that axe gives the issue: the previous heading in document order among those that
axe reads, visible to a screen reader, with `role="heading"` included. `AxeInspector` accepts `previous` for
`heading-order` only, at most 2,000 characters.

**A box marks the element.** Show in the page no longer outlines the element: an ancestor that hides its
overflow clipped the outline, such as `div.owl-wrapper-outer` around the carousel of the companies of Digitall
home. The panel adds a box to the body of the frame of Page Builder:

- over the part of the element that its ancestors show, with a gap of 2 pixels and a red border of 3 pixels.
  An element that an ancestor hides entirely gets the box of that ancestor. Since
  [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md), it gets the shown part of
  its nearest ancestor that shows, in another color and with a note.
- inside the scrollable area of the page, which it would widen otherwise: the box of a full-width element
  touches the edges of the page.
- above the page, with no pointer events, hidden from assistive technology.
- removed at the next Show in the page, and scrolled into view.

**The title of Show in the page** is the selector that it tries first: `editFrameSelector`, else `selector`.
The button of a group, which looks for a node, has no title. Since [060](060-an-issue-reads-the-same-in-both-views.md), the button reads "Show", and
"Show in the page" is its accessible name.

**The head of an open group sticks.** In By content, the title of the group with its counts, then the row
of Edit and Show in the page, stay at the top of the scroll area of the panel while the issues scroll under
them. The toolbar and the switch of the view scroll away. The head of the next group pushes it out. Once the
head sticks, a shadow shows under the buttons, as under the sticky head of a Collapsible of Moonstone.

Declined:

- **Compacting the `node.html` of axe in the panel only.** It cannot show a text that axe cut.
- **Closing the tags after the cut**, as `<h3><span>Digitall…</span></h3>`: it is longer, and `…` says that the
  element goes on.
- **A head of our own in place of the Collapsible of Moonstone**, which would stick as one block. The title
  and the buttons stick apart, the buttons under a title of a fixed height.

Open:

- The 5 issues `<a><img></a>` of Digitall home, the logos of the carousel, mark the whole carousel, not one
  logo. They share one `editFrameSelector`, the parent that the edit frame matched on its tag
  ([048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)), and in Page Builder, where the script of
  the carousel rebuilt the slides, it selects the wrapper of the slides. The 5 issues sit in the group of one
  company, all-Organic Foods. Settled by
  [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md): each issue finds the twin of its
  link in its company, sits in the group of that company, and marks one logo.
- The box does not follow an element that moves after the click, such as a slide, or an element in a part of
  the page that scrolls on its own.
- The buttons stick under a title of 40 pixels, a fixed height.
- An issue stored before keeps the markup of axe and has no previous heading until the next audit.

## Implemented (2026-12-11)

- **The markup.** `markup` of `checks/page.ts` replaces `opening`, for `runAxe`, the second `h1` of
  `pageHtml` and the autoplay of `ecodesign`. `collapseSpace` of `issues/compactHtml.ts` collapses the
  whitespace for `markup` and for `compactHtml`.
- **The heading before.** `runAxe` reads the first related node of the checks of `any` of an issue of
  `heading-order`. `Issue.previous` comes from the data, through `loadMainResource`, and `IssueItem` shows
  `previous → html`.
- **The server.** `AxeInspector` accepts `html` and `previous` for `heading-order`, and `html` for the other
  checks. `ForeignShape` does not change: `previous` belongs to axe.
- **The box.** `highlight` adds `#content-governance-highlight` to the body. `shownBox` cuts the box of the
  element by the box of each ancestor whose `overflow` is not `visible`, up to the body. Since
  [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md), `clippedBox` does it, and
  returns null when they hide all of it.
- **The head.** The button of the Collapsible and `.groupActions` stick, the title above the buttons: the
  buttons leave with the last issue, before the title, and slide under it. The shadow reads the class that
  Moonstone adds to the button of a Collapsible whose top scrolled away.
- **Tests.** `compactHtml.test.ts`, `checks/page.browser.test.ts` for `markup`, `highlight.browser.test.ts` for
  the box, and `AxeInspectorTest` for `previous`.

Measured on 2026-12-11 on Jahia 8.2.2 and jContent 3.8.2, from the panel in Page Builder, on Digitall home and
About:

- Every markup reads on one line. The longest `html` takes 161 characters on the home and 97 on About.
- The 3 issues of heading-order of the home show their heading before, such as
  `<h2>Our Companies</h2> → <h4>How to Use This Demo</h4>`.
- Show in the page on `<a><img></a>`: a box of 582 × 129 pixels frames the visible carousel, and the page
  stays 636 pixels wide. The box of the whole element took the page to 1,753 pixels. Since
  [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md), a box of one logo, at most
  153 × 119 pixels. On `<a>Read More</a>`, a box of 74 × 25 pixels frames the link.
- The head is 40 pixels high, with the buttons right under it at the top of the scroll area. The next head
  takes the top once it reaches it.
- 32 of the 52 Show in the page buttons of the home have a title. The others look for a node.
  [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md) adds a group, with its button, for
  each of the 5 other companies of the carousel.

## The original

v1 shows the `node.html` of axe as the text of a finding, with its `failureSummary` as context
(`checks/axe.js`), and outlines the element in Page Builder
([038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md)).

## Why

The developer, on 2026-12-11, from screenshots of the panel: the markup of an axe issue spread over three
indented lines, `<h3>` alone said nothing of the heading out of order, the red outline did not show on a logo
link, and the head of a long group scrolled away with its buttons.
