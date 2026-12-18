# 057 — The panel reads quietly: a grey Outdated, a line for the progress, empty states, and a resize gap

**Status:** accepted (2026-12-11), implemented (2026-12-11); revised (2026-12-16): a main resource never audited
shows the intro and its Audit button, without a chip; revises
[016](016-issues-are-relevant-until-their-inputs-change.md) and
[038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md)

## Decision

- **Outdated is grey.** The chip of the state Outdated takes the `default` color of the `Chip` of Moonstone,
  in place of `warning`. Yellow stays for minor issues ([056](056-counts-are-standard-chips-in-their-own-columns.md)).
- **The progress is a line.** While an audit runs, the step it waits for, such as "Running 4 rules in the
  browser", shows as a plain paragraph with a `Loader` of Moonstone before it, in place of a `Banner`. The
  messages at the end of an audit do not change.
- **Empty states.** A list with nothing to show uses the `EmptyData` of Moonstone in place of a line of text:
  a main resource with no issue, a tab with no issue, and the empty lists of Page overview and Site audit. Added
  on 2026-12-11: a main resource never audited, which showed nothing under its Audit button.
- **The resize handle is the gap.** The gap between Page Builder and the panel is the handle: the whole gap
  takes the pointer, shows the resize cursor and drags the width of the panel. The grip leaves the edge of the
  panel and sits in the gap. The keyboard still resizes it.
- **A narrow panel.** Added on 2026-12-11: the switch By content and By check sits at the right of the toolbar,
  also when it wraps under the Audit button. The tabs of the domains stay on one line that scrolls sideways,
  with no scroll bar: a side that hides tabs fades out, a vertical wheel scrolls the line while it can, and the
  selected tab and a tab that takes the focus scroll into view.

## Implemented (2026-12-11)

- **Outdated.** `STATES` (`AuditSummary.tsx`) gives `OUTDATED` the color `default`, as `NOT_AUDITED`: the two states
  differ by their label.
- **The progress.** The step is a paragraph after a small `Loader`, in the row of an audit started elsewhere
  (`.running`), with `aria-live="polite"`. The messages at the end of an audit keep their `Banner` (`Notice`).
- **The empty states.** `EmptyData` shows in four places. Every story of `EmptyData` in Moonstone has a title and a
  message, so each text has both. The title is "No issue" (`issues.noIssue`, in French "Aucun problème"), except in
  Page overview:

  | Where                                            | Message                                               | Before                                         |
  | ------------------------------------------------ | ----------------------------------------------------- | ---------------------------------------------- |
  | A main resource with no issue (`panel.none`)     | The last audit found nothing to fix.                  | No issue: the last audit found nothing to fix. |
  | A tab with no issue (`domains.none`)             | The last audit found nothing to fix in this domain.   | No issue in this domain.                       |
  | Site audit, no issue (`issues.siteNone`)         | The site rules found nothing to fix.                  | The site rules found no issue.                 |
  | Page overview, no row matches (`issues.noMatch`) | No page or main resource matches. Title: "No results" | The same message, no title                     |

  The French messages follow the English ones, and the title of Page overview is "Aucun résultat"
  (`issues.noMatchTitle`). In the panel, `EmptyData` takes the height that is left and centers its text. A main
  resource with no issue shows one `EmptyData`: in By check, it takes the place of the empty tab, which would say the
  same under it. On the site pages, it sits under the head of the table or under the date of the last audit. The
  other empty texts stay a line: no rule applies to the site (`issues.noRules`, with its link), no site rule applies
  (`issues.noSiteRules`), and the site rules have not run yet (`issues.siteNotAudited`).

- **A main resource never audited** shows, while no audit runs, `EmptyData` with an intro to content governance
  (`panel.intro.title`, `panel.intro.message`), and the Audit button under it, centered. The toolbar and the chip
  Not audited do not show: the intro already says that no audit ran. `EmptyData` of Moonstone has no place for an
  action, so the button follows it in one centered column. Once an audit starts, the button returns to the toolbar,
  where it loads. The toolbar shows the chip Outdated only. A main resource with no issue shows its `EmptyData` when its audit is outdated too, not
  only when it is up to date: its last audit still found nothing.

- **The gap.** `useDock` writes the right padding of the content area of jContent to the variable `--dock-gap` of
  the panel: 24 pixels in Page Builder and in the list. The handle is a child of the panel, as wide as that padding,
  placed at its left and as high as the panel. So it covers the gap exactly, from the right edge of the frame of
  Page Builder to the left edge of the panel. The grip, `HandleResize`, sits in its middle. It is grey, and takes the
  accent color on hover, during a drag and with the focus of the keyboard. A button other than the main one does not
  start a drag. Without a content area, the handle takes the width `--spacing-large`.
- **A narrow panel** (added on 2026-12-11). The switch takes `margin-left: auto` in the toolbar. The tabs sit
  in a wrapper, since `Tab` of Moonstone drops its ref, with `overflow-x: auto` and `scrollbar-width: none`.
  `useScrollingBar` sets `data-hidden` to the sides that hide tabs, at each scroll and resize, and a
  `mask-image` fades each such side over 24 pixels. Its wheel listener turns `deltaY` into `scrollLeft`, and
  lets the event pass at an end. `reveal` scrolls the selected tab, and a tab that takes the focus, 24 pixels
  past the edge, out of the fade.
- **The width** does not change with 057. It is 560 pixels by default and 360 at least. At most, it is the width of
  the content area less 480 pixels, which Page Builder keeps. An arrow key changes it by 16 pixels. The browser
  keeps it in `localStorage` (`content-governance.panelWidth`).

Verified on 2026-12-11 on Jahia 8.2.2 and jContent 3.8.2, in the Chromium of Playwright at 1,600 × 1,000 pixels
with its scroll bars shown, on Digitall About, the panel at 560 pixels:

- The gap runs from x 1,016 to 1,040. Each column from 1,016 to 1,039 is the handle, with the cursor
  `col-resize`. At 1,015 and before, the point is in the frame of Page Builder, and at 1,040 and after, in the
  panel.
- The scroll bar of Page Builder is 15 pixels wide, inside its frame, from 1,001 to 1,015. A click at 1,015, its
  last column, scrolls the frame by 776 pixels. A click at 1,016 does not scroll it and leaves the width.
- A drag of 200 pixels to the left, across the frame, widens the panel from 560 to 760 pixels, and a drag of 120
  back gives 640. A drag to the right edge stops at 360, and to the left at 764, 1,244 less 480. A drag with the
  right button changes nothing.
- With the focus on the handle, three ArrowLeft give 608 pixels and one ArrowRight 592. `aria-valuenow` follows,
  and 592 stays after a reload.
- The title of a content of About was edited and saved, then restored. The panel and the table of Page overview
  showed the chip Outdated in grey.
- An audit takes under a second. With the request of each step held for 2.5 seconds, the panel showed "Starting
  the audit…", "Running 6 rules in the browser…" and "Waiting for the server rules…", each a paragraph after a
  loader.
- Each empty state showed:
  - Page overview of Digitall, filtered on a path that matches nothing.
  - Site audit of Digitall, for one audit with the checks that find an issue there disabled: `invalidSitemap`,
    `robotsPresent` and `llmsPresent`. A rule with all its checks disabled no longer applies, and the page then
    reads "No site rule applies to this site."
  - The panel on Luxe home, for one audit with the system rules of main resources limited to Digitall except
    "Titles have 30 to 60 characters…" and "Replace placeholder text…". The tab Writing had no issue. Then
    for one audit with "Replace placeholder text…" alone, the main resource had no issue.
  - The checks and the rules went back to their values. The site rules of Digitall and the 6 main resources
    that had an audit were audited again.

Verified on 2026-12-11, the panel at 360 pixels on Digitall About: the switch wraps under the Audit button, at
the right end of the toolbar. The 4 tabs take 506 pixels on one line of 320, with no gutter under them. At the
start the right side fades, scrolled by 90 pixels both sides fade, and at the end the left side. Clicking
Performance while the line shows its start scrolls it into view, its underline and its chips inside the line.
Three wheels of 100 pixels over the tabs scroll them by 100, then to their end at 186, then pass to the panel;
back at the start, the wheel passes too. With Tab, each tab takes the focus in view, its ring whole.

Open:

- In the table of Page overview, the grey of a `default` chip is close to the grey of the page of jContent. The
  chips Outdated and Not audited read by their label more than by their shape.

## The original

v1 docks its drawer beside the page, and an 8-pixel strip on its left edge drags its width; the arrow keys
resize it once the strip has the focus.

## Why

- A warning color on Outdated read as a third severity beside major and minor. Outdated says the issues may
  have changed, not that something is wrong.
- A banner for a step of a few seconds drew more attention than the issues it waits for.
- The grip inside the panel was a target of a few pixels, beside the scroll bar of Page Builder.
