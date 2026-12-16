# 048 — A foreign issue finds its node in the edit frame

**Status:** accepted (2026-12-11), implemented (2026-12-11); settles tier 2 of
[007](007-issues-trace-back-to-content.md), revises [032](032-checks-of-the-rendered-page-run-in-the-browser.md)
and [038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md); revised by
[051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md): Show in the page; by
[052](052-an-audit-spares-the-exchanges-with-the-server.md): one request resolves the paths; by
[053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md): a parent looks for the twin of the element

## Decision

**The foreign rules run on the preview.** The browser renders `/cms/render/default/<language><path>.html`, as
a visitor gets it. The edit frame flattens the interactive components, so its issues would not be those of the
live site.

**Each issue of an element keeps one selector**: the selector of the library, such as the `target` of axe, or
the `cssPath` of the element for the checks of the module.

**The edit frame names the node.** Once the rules have run, the browser fetches the edit frame of the main
resource, `/cms/editframe/default/<language><path>.html?redirect=false`, the URL that Page Builder loads, once per
audit and only when an issue has an element. It parses the HTML with no script (`Document.parseHTMLUnsafe`),
then removes the markers (`[jahiatype]`) from a copy, each replaced by its children, and keeps the marked
original of each element of the copy. Without its markers, the edit frame has the structure of the preview, so
the selectors of the preview match in it. For each issue:

- The selector matches when it selects one element of the copy with the tag and the text of the element of
  the preview, without the text of scripts and styles. Otherwise the browser takes the parent of the element in
  the preview, its `cssPath`, and tries again, on the tag only: the text of a parent includes what the scripts
  of the preview built. At `body`, or for `html` and `body` themselves, the issue targets the main resource.
  Revised by [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md): the nearest parent found
  that holds one twin of the element gives that twin, and the first parent found stands for the element only
  when no parent holds one.
- The nearest marker around the matched element, in the marked original, gives the node by its `path`. The
  browser resolves the paths of an audit to uuids with one GraphQL query.
  - `jahiatype="mainmodule"` marks the main resource: what the template renders, such as the header and the
    footer, lands there.
  - A `jahiatype="module"` marker of type `existingNode` is a content, `absoluteArea` a node of another page,
    `area` or `list` the area or the list when the element belongs to it, such as the title that a list with a
    custom view renders.
  - A placeholder (`path="*"`) and a path that names no node, such as the `/virtualArea/menu` of Luxe, pass to
    the next marker out.

An issue of the page, with no element, targets the main resource.

**The target keeps two selectors.** `selector` is the selector of the library in the preview: it matches the
live site. `editFrameSelector` is the `cssPath` of the matched element in the marked original: Show in page
uses it in the frame of Page Builder, which keeps its markers, then the marker of the node. The names may
change.

**A node outside the main resource.** The template can render an area of another page, and a content can
reference a content stored elsewhere. The issue targets that node anyway, and stays stored with the audit of
the main resource, as if the node lived under it. The server does not check where the node lives.

**Tests.** The derivation and the matching need a DOM: they run in the browser mode of Vitest.

Declined:

- **Running the foreign rules in the edit frame.** Its issues would differ from the live site.
- **Checking that the node of an issue lives under the main resource**, for now.
- **A hidden frame of the edit frame**, which runs its scripts. It matched 92% of the issues of the spike
  against 83% for the parsed HTML, the difference being elements that scripts build, such as a video player.
  But it runs the JavaScript of the page inside jContent, writes into its globals
  (`contextJsParameters.ckeCfg`), fires about 50 requests per audit on Digitall, and needs a guessed wait
  for the widgets to build. The parent fallback sends those elements to the content that renders them.
- **A list of candidate selectors, from the most to the least specific** (`#id`, tag with stable attributes,
  path from the nearest id, path from the body). Once the markers are removed, the selector of the library
  decided 107 of 111 matches of the spike, and the others decided 4.

Open:

- A selector can still match another element with the same tag and text. We live with it.
- A parent matches on its tag only, so the parent fallback matched every issue of the 4 pages below. No
  check says that the parent of the edit frame sits where the parent of the preview sits, as the spike
  checked for the selectors. Settled in part by
  [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md): a parent narrows the search for the
  twin of the element, and stands for it on its tag only when no parent holds a twin, 7 of the 94 issues.
- Show in the page marks nothing for an element with no box in Page Builder, such as a link of a collapsed
  menu or a `jsm-island` of Luxe: 9 of 94 issues. It could mark the first ancestor with a box.
  Settled by [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md): the nearest ancestor that
  shows, with a note.
- `/virtualArea/menu` is on every page of Luxe, so `nodesByPath` fails on each audit of Luxe and the browser
  asks for each path alone: 10 queries on the blog. Settled by
  [052](052-an-audit-spares-the-exchanges-with-the-server.md): one query whatever paths name no node.
- Tier 3 of [007](007-issues-trace-back-to-content.md), the property of the node, stays open.

## Implemented (2026-12-11)

- **The element.** `ForeignIssue.element` keeps the element of the preview of each issue: `issue()` of
  `checks/page.ts` sets it for the checks of the module, and `runAxe` resolves the `target` of axe in the
  preview, an element of a shadow tree to its host. `runForeignRules` calls `findNodes` before it removes the
  frame, and sends each issue without its element. When the edit frame fails, the issues stay on the main
  resource and the audit goes on.
- **The edit frame**, `panel/editFrame.ts`. `auditMainResource` builds its URL with the context path, as the
  URL of the preview. `findNodes` fetches it only when an issue has an element. `parseEditFrame` parses it
  with `Document.parseHTMLUnsafe`, removes the `id` of each marker, which changes at each render, clones the
  document, maps each element of the clone to the element of the marked original, then replaces each marker
  of the clone by its children. `matchElement` tries the selector of the issue, with the tag and `textOf`,
  the text without `script`, `style`, `noscript` and `template`, then the `cssPath` of each parent on the tag
  only, up to `body`; since [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md), the twin
  of the element in the nearest parent that holds one, else the first parent. `markerPaths` lists the paths
  of the `module` markers around the marked element, innermost first, up to `mainmodule`, without the
  placeholders. `place` adds `editFrameSelector`, the `cssPath` of the marked element in the marked original.
- **Paths to uuids.** `nodeUuids` of `auditMainResource.ts` asks `jcr { nodesByPath }` once for the paths of
  the audit. When it fails, one path naming no node fails it all, so it asks `nodeByPath` for each path in
  parallel and drops the paths that fail. Since [052](052-an-audit-spares-the-exchanges-with-the-server.md),
  one query holds a `nodeByPath` for each path, and a path that names no node nulls its own field only. The
  first path of an issue that names a node gives its `nodeUuid`, else the main resource keeps it.
- **The server.** `Shapes.LOCATOR_KEYS` holds `selector` and `editFrameSelector`. `ForeignShape` and
  `AxeInspector` require `selector` and accept `editFrameSelector`, at most 2,000 characters each.
  `ForeignRunner` keeps its check of the form of the uuid.
- **The panel.** `toIssues` reads `editFrameSelector` into `Target`. `find` of `highlight.ts` tries
  `editFrameSelector`, then `selector`, then the marker whose `path` is the node of the issue; since
  [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md), a hidden element gives its
  container. Each issue with no property passed its node to Show in the page, until
  [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md) kept the button for an issue of an
  element. Edit and By content
  ([049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md)) read the node of the issue, and
  `loadMainResource` loads the labels of every node of the issues.
- **Tests.** `editFrame.browser.test.ts` runs in the browser mode of Vitest, on a fixture modelled on the
  edit frame of Digitall About: the markers of an area, a content, a placeholder, an `absoluteArea`, the
  `/virtualArea/menu` of Luxe, a list that adds a text for the editor, and elements that a script builds.
  `AxeInspectorTest` and `ForeignInspectorsTest` cover the new key.
- **Dev dependencies**, for the browser mode ([014](014-front-end-stack.md)): `@vitest/browser-playwright`
  5.1.2 (MIT) and `playwright` 1.65.2 (Apache-2.0). They bring `@vitest/browser` 5.1.2, `@vitest/ui` 5.1.2,
  `playwright-core` 1.65.2 (Apache-2.0), `ws`, `sirv`, `pngjs`, `fflate`, `@blazediff/core` and smaller
  packages, all MIT but `flatted` (ISC). `playwright` 1.66.0 was too recent for the age gate of Yarn.

Measured on 2026-12-11 on Jahia 8.2.2 and jContent 3.8.2, from the panel in jContent, with the rules that
the module seeds, on Digitall About, home and newsroom and the Luxe blog. 94 issues of an element:

| Page              | Issues of an element | Another node | Main resource, through `mainmodule` | Main resource, no match |
| ----------------- | -------------------- | ------------ | ----------------------------------- | ----------------------- |
| Digitall About    | 11                   | 4            | 7                                   | 0                       |
| Digitall home     | 53                   | 47           | 6                                   | 0                       |
| Digitall newsroom | 17                   | 7            | 10                                  | 0                       |
| Luxe blog         | 13                   | 8            | 5                                   | 0                       |
| Total             | 94                   | 66 (70%)     | 28 (30%)                            | 0                       |

- Every issue matched, against 83% for the selectors alone in the spike and 92% for the hidden frame. Of the
  37 axe issues whose markup the edit frame can be compared with, the selector of axe matched 27, and a
  parent 10: 6 slides that the carousel of Digitall home wraps in `.owl-item`, which land on the company
  that each slide renders, a button of the home, and 3 dates of the news list of the newsroom. The spike ran
  every rule of axe on 6 pages; this run ran the seeded rules on 4. Corrected by
  [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md): the 6 slides all landed on the
  first company, all-Organic Foods; since 053, each lands on its company through its twin.
- The nodes: 19, among them the footer of Luxe (`footerNavLinkArea`, an `absoluteArea` of the home)
  and a company of Digitall stored under another page. 25 since
  [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md), with the 5 other companies of the
  carousel and a news item of the newsroom.
- Show in the page, in Page Builder: `editFrameSelector` found 84 of the 94 elements, the marker 1, and 9 have
  no box. Clicked in the panel, it marked 3 issues on each page.
- By content: on Digitall home, the group of the highlight "Leading by Example" shows an axe issue on its
  "Read More" link next to the issue of a server rule on its title. Five nodes of the home hold both.
- The audit takes 3.5 to 4 seconds on Digitall and 0.5 seconds on the Luxe blog, with one more request for
  the edit frame and one query for the paths, or one per path on Luxe. One on Luxe too since
  [052](052-an-audit-spares-the-exchanges-with-the-server.md).

## The spike (2026-12-11)

Six pages of Jahia 8.2.2 and jContent 3.8.2, in English: About, the home, the newsroom and the events of
Digitall, the home and the blog of Luxe, with every default rule of axe, 121 issues of an element.

- A marker names its node by `path` only. Its `id` is `module<uuid>`, a new value at each render.
- The edit frame holds none of the chrome of Page Builder: jContent adds `#jahia-portal-root` to its own frame
  only.
- Matched to a node: 60% in the edit frame as rendered, 92% in a hidden frame without its markers, 83% in the
  parsed HTML without its markers. The tag and text check refused 23 selectors on 12 issues, such as an
  `:nth-child` that selected the next news item, and every accepted match sat where the element of the preview
  sat.
- The nearest markers: 69 contents, 35 main resources, 6 nodes of another page (`absoluteArea`, such as the
  footer), none an area or a list.
- The edit frame differs from the preview where the server renders an editor (the slider of Digitall), where
  a list adds texts for the editor, and in its links: `href` starts with `/cms/editframe/` instead of
  `/cms/render/`.
- Both ways take about 200 ms on Digitall and 50 ms on Luxe, mostly the render on the server. The parsed HTML
  fires one request.

The scripts and the results are in `scratchpad/cg2-048-spike/` of the Cortex harness, outside this repository.

## The original

A v1 `Finding` holds one locator, a CSS selector of the server render or of the preview, and the content and the
property when its check knows them. The v1 panel looks for the element in the frame of Page Builder by that
selector (`locateInFrame`), and offers Edit only when the check named the property.

## Why

Every foreign issue pointed to the main resource, so "By content" could not show an axe issue next to the
issues of the server on the same content ([007](007-issues-trace-back-to-content.md),
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md)), and Edit opened the page. A selector of the
preview often misses in Page Builder, which adds its own markup
([038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md)): a list of candidates from the most to the
least specific finds the element more often, and the markers of the edit frame name its node. Part 4 of the
prototype comes before part 3 ([069](069-the-first-v2-release-is-a-prototype-whose-data-model-must-last.md)): a fixer needs to know what it fixes.
