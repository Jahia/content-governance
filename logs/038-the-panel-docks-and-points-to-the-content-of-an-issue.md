# 038 — The panel docks beside the page and points to the content of each issue

**Status:** accepted (2026-12-10); revised by [048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md): the next step is chosen;
by [050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md): a box marks the element, and the markup is short;
by [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md): when Show in the page shows, and a hidden element marks its container;
by [057](057-the-panel-reads-quietly.md): the progress is a line with a loader, and the gap beside the panel resizes it;
by [060](060-an-issue-reads-the-same-in-both-views.md): Show in the page reads "Show", and the buttons of an issue sit at the right of its top line

## Decision

- **Docked.** The panel opens under the header of jContent, on the right of its content area, and the
  content area narrows by the width of the panel, 440 pixels, as the preview of jContent does. Since
  [057](057-the-panel-reads-quietly.md), the contributor drags the width, 560 pixels by default. The header,
  its search, its preview and its publication buttons stay usable. On a screen too narrow to keep 480
  pixels of content, the panel covers the content area instead. This replaces the fixed column of
  [028](028-the-panel-audits-the-main-resource-in-jcontent.md).
- **State first.** Under its title, the panel shows the name and the path of the main resource, its state
  and its last audit ([037](037-the-browser-rates-a-main-resource-as-relevant-or-outdated.md)), then the
  issues. The button reads **Audit** on a main resource never audited, and **Audit again** otherwise.
- **Progress.** While its audit runs, the panel says which step it waits for: the start, the foreign rules
  in the browser, with their count, or the stored issues of the server rules. When it ends, a message
  says that the issues are stored, that a newer audit replaced it, that the browser issues were refused,
  or which foreign rules could not run and keep their previous issues
  ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)).
- **Audits started elsewhere.** When `running` lists an audit that this panel did not start, from another
  tab or another contributor, the panel shows who started it and when, reads `mainResource` every 2
  seconds, and reads the issues again once no audit runs.
- **Edit.** A group by content that points to a content has an **Edit** button, which opens Content Editor
  on it (`CE_API.edit`). Since [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md),
  each issue line of By check has the Edit button of its node; since [060](060-an-issue-reads-the-same-in-both-views.md), at the right of its top line,
  which names the node. When the contributor closes Content Editor, the panel reads the issues again. The
  button does not focus the field: Content Editor offers no way to.
- **Show in the page.** An issue of a foreign rule, and a group that points to a content of the main
  resource, have a **Show in the page** button. Since [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md), an issue has it only
  when it points to an element. Since [060](060-an-issue-reads-the-same-in-both-views.md), the button reads "Show", and "Show in the page" is its
  accessible name. It marks the element in Page Builder with a red outline
  and scrolls to it, when Page Builder shows this main resource in this language:
  - an issue with a selector, such as an axe-core issue, marks the first element that the selector finds
    in Page Builder, outside its own layer (`#jahia-portal-root`); since
    [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md), the first that shows, else
    the nearest container that shows it;
  - a content marks the module of Page Builder whose `path` is the path of the content.
    When nothing matches, the issue says so, and asks to open the page in Page Builder or to audit it again.
- **Markup.** An issue of a foreign rule shows the markup of its element, its `html` data, cut to 3 lines,
  so that the issues of one check no longer read the same.

Declined:

- **Width resizing, as v1 does.** A fixed width is enough for a first docked panel. Since
  [057](057-the-panel-reads-quietly.md), the gap between Page Builder and the panel resizes it, and the browser
  keeps the width.
- **Matching the elements of the preview in Page Builder**, as v1 does (`locateInFrame`). Page Builder
  adds its own markup around each content, so a selector of the rendered page can miss its element. The
  next step is to resolve the element to its content when the issue is stored
  ([007](007-issues-trace-back-to-content.md), part 4).

Open:

- A selector that relies on the position of an element, such as `:nth-child`, can mark the wrong element
  in Page Builder, which adds elements.
- Show in the page does nothing outside Page Builder, such as on a news item opened from the list of
  content folders.

## The original

The v1 panel docks beside the frame of Page Builder with a width that the contributor drags and the
browser keeps (`useDock.js`). Its "Highlight on the page" outlines the element in Page Builder when it
shows the page, else in its own preview, and matches the element of the preview in Page Builder by its id,
its tag, its target and its text (`editFrame.js`). Its Edit button opens Content Editor on a finding that
names a content and a property, and opens the panel again when the editor closes.

## Why

The panel of [028](028-the-panel-audits-the-main-resource-in-jcontent.md) covered the publication buttons
and the right of the page, so a contributor closed it to act on an issue. Each issue now leads to the
content to fix, and the state says whether the list is still worth reading.
