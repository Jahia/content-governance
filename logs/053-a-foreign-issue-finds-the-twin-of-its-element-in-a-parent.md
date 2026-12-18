# 053 — A foreign issue finds the twin of its element in a parent

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md) and
[050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md)

## Decision

**A parent narrows the search for the element.** When the selector of an issue finds no element of the copy
with the tag and the text of the element of the preview, the browser climbs the parents of the element in the
preview up to `body`, as in [048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md). In each parent
whose `cssPath` selects one element of the copy with its tag, it looks for the twin of the element: an element
with the same tag, the same attributes and the same text, a link of the edit frame read as a link of the
preview, `/cms/render/` for `/cms/editframe/`.

- The nearest parent that holds exactly one twin gives that twin, and its markers give the node.
- A parent that holds no twin, or several, passes to the next parent out.
- When no parent holds one, the first parent found stands for the element, as in 048, and at `body` the main
  resource.

The twin sits under the marker of its own node, so the parent no longer needs to sit where the parent of the
preview sits.

Declined:

- **The twin in the first parent found only.** On Digitall home, the script of Owl Carousel moves the slides
  of the companies into `div.owl-wrapper-outer`, whose `cssPath` selects in the copy the slide of the first
  company. That slide holds the twin of the first logo only. The issues of the other logos stayed on
  all-Organic Foods: no issue of the 5 pages moved.
- **The tag, the text, `href` and `src` only.** It gave the same nodes on the 5 pages. But an element with no
  text and no link, such as an icon `<i>`, would find a wrong twin in a parent that holds one other icon.
  With every attribute, an attribute that a script changed gives no twin, and the parent as before.

Open:

- A twin can be another element with the same markup, when the element itself is not in the edit frame, such
  as a link that a script copied. We live with it, as with the selector.
- A parent with no twin still stands for the element on its tag only: 7 of the 94 issues of the 4 pages of 048. The 4 images of the slider of Digitall home, which the edit frame renders as an editor, land on the
  slider, and 3 images of the Luxe blog on the main resource.

## Implemented (2026-12-11)

- **The matcher.** `matchElement` of `panel/editFrame.ts` keeps the first parent found, and returns the twin
  of the nearest parent that holds one. `isTwin` compares the tag, then the attributes, each value of the
  copy read through `asPreview`, then `textOf`. The candidates are the elements of the parent with the tag
  of the element.
- **Tests.** `editFrame.browser.test.ts`: a carousel whose script moved the slides into wrappers, where the
  twin of a link and of its image lies in the second parent found. The news item "Launch", which a selector
  of another text missed, and the item that a selector of several elements missed, are their twins in the
  list. The button that a script built keeps its parent.

Measured on 2026-12-11 on Jahia 8.2.2 and jContent 3.8.2, from the panel in jContent, with the rules that
the module seeds, on the 4 pages of 048 and the Luxe home, 119 issues of an element:

| Page              | Issues of an element | Selector | Twin | Parent | Moved |
| ----------------- | -------------------- | -------- | ---- | ------ | ----- |
| Digitall home     | 53                   | 25       | 24   | 4      | 19    |
| Digitall About    | 11                   | 11       | 0    | 0      | 0     |
| Digitall newsroom | 17                   | 11       | 6    | 0      | 3     |
| Luxe blog         | 13                   | 10       | 0    | 3      | 0     |
| Luxe home         | 25                   | 22       | 0    | 3      | 0     |
| Total             | 119                  | 79       | 30   | 10     | 22    |

- 22 issues moved, each to the node of the marker around its twin. None moved to the node of another
  element.
  - Digitall home, 19: the 6 logos of the carousel of the companies, the link of axe (`link-name`) and the
    image of the checks of the module (`imageDimensions`, `lazyLoading`, `oversizedImages`). all-Organic
    Foods keeps its own, and the others go to all-Med, All-Realty, all-sports, all-Movies and all-News: the
    twin has the `href` of the company or the `src` of its logo.
  - Digitall newsroom, 3: the image `x-mas.jpg` of "all-Movies Adds To Holiday Movies" leaves the news
    all-Organic Foods Network Gains, whose marker held the parent found, for its own news.
- The nodes other than the main resource of the 4 pages of 048: 25, against 19. By content on Digitall home:
  a group for each company of the carousel, with its link and its images, 20 groups against 15.
- Show in the page, in Page Builder, on each of the 6 `<a><img></a>` of Digitall home: a box of one logo, at
  most 153 × 119 pixels, where it framed the visible carousel, 582 × 129 pixels
  ([050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md)).
- The audit takes the same time: 3.4 to 3.8 seconds on Digitall, 0.4 seconds on Luxe.
- A replay of the matching in the browser, on the stored issues of the audit before the change, gave the same
  nodes as the audit after it.

The scripts and the screenshots are in `scratchpad/cg2-052/` of the Cortex harness, outside this repository.

## The original

v1 finds no node for an element of the rendered page: it looks for the element in the frame of Page Builder
by its selector (`locateInFrame`).

## Why

The developer, on 2026-12-11: on Digitall home, the logos of the carousel all sat in the group of
all-Organic Foods, and Show in the page marked the whole carousel
([050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md)). The parent fallback of 048
matched a parent on its tag only, and no check said that the parent found sits where the parent of the
preview sits (048, Open). A script that moves elements, such as a carousel, puts in that place an element of
another content.
