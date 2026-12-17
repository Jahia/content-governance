# 038 — The panel docks beside the page, audits the main resource, and points to the content of each issue

**Status:** accepted (2026-12-10); revised by [048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md): the
issue of an element finds its node; by [050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md): a
box marks the element, and the markup is short; by
[051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md): when Show in the page shows, and a
hidden element marks its container; by [054](054-a-site-where-the-module-is-disabled-shows-none-of-its-entries.md):
the button shows only on a site where the module is enabled; by [057](057-the-panel-reads-quietly.md): the progress
is a line with a loader, and the gap beside the panel resizes it; by
[060](060-an-issue-reads-the-same-in-both-views.md): Show in the page reads "Show", and the buttons of an issue sit
at the right of its top line; by [062](062-show-and-hover-borrow-the-chrome-of-page-builder-by-a-hack.md): Show on
a node opens its box in Page Builder; revised (2026-12-16): the message at the end also names the groups that
failed on the server, and a frame sent to another origin or an audit aborted by closing the panel fails its groups;
by [070](070-a-long-list-keeps-its-first-issues.md): a check keeps its first 100 issues; merges 028 (2026-12-16)

## Decision

- **The button.** The panel opens from a button in the header of jContent, like v1: an `action` with the target
  `headerPrimaryActions:890`, labelled "Content governance". The button shows when the path that jContent shows, or
  the `path` that the header gives the action, is a `jnt:page` or a `jmix:mainResource`, such as a news item, on a
  site where the module is enabled ([054](054-a-site-where-the-module-is-disabled-shows-none-of-its-entries.md)).
  It follows that path and the content language of jContent, and a click opens or closes the panel. A change of the
  main resource or of its language starts a new panel.
- **Docked.** The panel opens under the header of jContent, on the right of its content area, and the content area
  narrows by the width of the panel, as the preview of jContent does. The contributor drags the width, 560 pixels
  by default ([057](057-the-panel-reads-quietly.md)). The header, its search, its preview and its publication
  buttons stay usable. On a screen too narrow to keep 480 pixels of content, the panel covers the content area
  instead.
- **State first.** Under its title, the panel shows the name and the path of the main resource, its state and its
  last audit ([016](016-issues-are-relevant-until-their-inputs-change.md)), then the issues
  ([049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md)). The button reads **Audit** on a main
  resource never audited, and **Audit again** otherwise.
- **The audit.** The Audit button runs a main resource audit
  ([021](021-the-halves-of-an-audit-meet-in-the-store.md)):
  1. It calls `auditPage`, and the panel shows that the audit runs.
  2. When the audit has foreign groups, the browser runs them and calls `submitForeignIssues`, which lists each
     foreign group as ran or as failed.
  3. It reads `auditState` every 2 seconds until the audit is no longer `RUNNING`
     ([045](045-the-api-rates-and-the-browser-presents.md)), then reads the issues again.
- **The foreign groups** run on the main resource rendered in the content language,
  `<context>/cms/render/default/<language><path>.html`, in an iframe outside the screen, 1280 by 900 pixels
  ([048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)):
  - **axe-core**: the browser injects `axe.min.js` into the page and runs the axe rules of the enabled checks of
    the group, whose ids are the ids of the rules.
  - **Ecodesign** reads the resource timings of the page and its images
    ([032](032-checks-of-the-rendered-page-run-in-the-browser.md)).
  - A group of another type, a group that throws, a page that does not render, with a status of 400 or more, a
    frame sent to another origin, and an audit aborted by closing the panel are reported as failed, and keep
    their issues ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)). No group has a deadline of its own.
  - When `submitForeignIssues` refuses the issues, the panel shows the error and waits for the server half only.
  - `axe-core` 4.14.1 (MPL-2.0) is a dev dependency: Vite bundles it as a separate chunk, which loads at the
    first audit only.
- **Progress.** While its audit runs, the panel says which step it waits for: the start, the foreign groups in
  the browser, with their count, or the stored issues of the server groups. When it ends, a message says that the
  issues are stored, that a newer audit replaced it, that the browser issues were refused, or which groups could
  not run, in the browser or on the server, and keep their previous issues
  ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)).
- **Audits started elsewhere.** When `running` lists an audit that this panel did not start, from another tab or
  another contributor, the panel shows who started it and when, reads `mainResource` every 2 seconds, and reads
  the issues again once no audit runs.
- **Edit.** A group by content that points to a content has an **Edit** button, which opens Content Editor on it
  (`CE_API.edit`). In By check, each issue line has the Edit button of its node, at the right of its top line
  ([051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md),
  [060](060-an-issue-reads-the-same-in-both-views.md)). When the contributor closes Content Editor, the panel reads
  the issues again, so an edit shows the main resource as outdated at once. The button does not focus the field:
  Content Editor offers no way to.
- **Show.** An issue of an element, and a group of a node other than the main resource, have a **Show** button,
  whose accessible name is "Show in the page". It works when Page Builder shows this main resource in this
  language. [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md) states what it marks,
  and [062](062-show-and-hover-borrow-the-chrome-of-page-builder-by-a-hack.md) how. When nothing matches, the issue
  says so, and asks to open the page in Page Builder or to audit it again.

Declined:

- **A panel registry for the tabs of other modules**, as v1 has (`contentGovernancePanel`). The panel has one
  view, and no module adds one yet.
- **Running axe-core on the frame of Page Builder.** That frame holds the markup of edit mode, such as the boxes
  of the areas, so its issues are not those of the page that a visitor sees.
- **The axe-core texts in the interface language.** A stored issue holds no text
  ([015](015-every-text-is-translated.md)): the messages come from the inspector, so the browser needs no locale
  of axe-core.
- **Matching the elements of the preview in Page Builder**, as v1 does (`locateInFrame`). Page Builder adds its
  own markup around each content, so a selector of the rendered page can miss its element.
  [048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md) resolves the element to its node when the issue
  is stored.

Open:

- Show does nothing outside Page Builder, such as on a news item opened from the list of content folders.
- The weight counts what the page loads before its `load` event. A resource of another origin without
  `Timing-Allow-Origin` counts as 0 bytes.

## The original

v1 adds an action with the target `headerPrimaryActions:890` (`init.jsx`), whose component reads the path and the
language of jContent from Redux, and opens a non-modal `<dialog>` in a portal under `document.body`, docked beside
the frame of Page Builder with a width that the contributor drags and the browser keeps (`useDock.js`). The drawer
runs its checks on a preview iframe of `/cms/render/default/<language><path>.html`, injects `axe.min.js` into it
from the module, and reads the weight of the page from its resource timings (`checks/axe.js`,
`checks/pageMeasure.js`). It posts the whole audit at the end (`saveAudit`,
[009](009-foreign-issues-are-bound-to-an-audit.md)). Its "Highlight on the page" outlines the element in Page
Builder, and its Edit button opens Content Editor on a finding that names a content and a property.

The first panel of v2 was a fixed column on the right of the screen, which covered the publication buttons and
the right of the page.

## Why

A contributor audits the main resource that they edit, where they edit it. The header of jContent is where v1 put
its button, so a v1 user finds it in the same place. The rendered page in an iframe is what a visitor gets, and
its own window gives axe-core and the resource timings the right document. Each issue leads to the content to fix,
and the state says whether the list is still worth reading.
