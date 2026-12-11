# 028 — The panel lists the issues of the main resource in jContent and audits it

**Status:** accepted (2026-12-09); revised (2026-12-10) by [035](035-issues-group-by-content-or-by-rule-major-first.md), [036](036-a-check-is-labelled-by-the-property-of-its-rule-type.md), [037](037-the-browser-rates-a-main-resource-as-relevant-or-outdated.md) and [038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md); revised by
[054](054-a-site-where-the-module-is-disabled-shows-none-of-its-entries.md): the button shows only on a site
where the module is enabled

## Decision

- The panel opens from a button in the header of jContent, like v1: an `action` with the target
  `headerPrimaryActions:890`, labelled "Content governance". The button shows when the path that jContent
  shows, or the `path` that the header gives the action, is a `jnt:page` or a `jmix:mainResource`, such as
  a news item. Since [054](054-a-site-where-the-module-is-disabled-shows-none-of-its-entries.md), only on a
  site where the module is enabled. It follows that path and the content language of jContent, and a click
  opens or closes the panel.
- The panel is a fixed column on the right of the screen, in a portal under `document.body`, with a close
  button. A change of the main resource or of its language starts a new panel.
- The panel reads `mainResource(path, language)` and shows its stored issues, grouped by rule in the order
  of `rules(siteKey)`, then by check, with the list of the site page ([027](027-the-first-ui-lists-the-issues-of-a-site.md)):
  the label of the rule, the count and the severity of each check, the message of each issue in the interface
  language, and the mark of a failed rule ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)).
- The **Audit** button runs a main resource audit ([021](021-the-halves-of-an-audit-meet-in-the-store.md)):
  1. It calls `auditPage`, and the panel shows that the audit runs.
  2. When the audit has foreign rules, the browser runs them and calls `submitForeignIssues`, which lists
     each foreign rule as ran or as failed.
  3. It reads `mainResource` every 2 seconds until no half of the audit id runs. The audit then ends as
     stored, when its audits list the audit id for each half that ran, or as lost, when a newer audit
     replaced it or it expired. The panel says which, and reads the issues again.
- The browser runs the foreign rules on the main resource rendered in the content language,
  `<context>/cms/render/default/<language><path>.html`, in an iframe outside the screen, 1280 by 900
  pixels:
  - **axe-core** (`contentgovernance:axeRule`): the browser injects `axe.min.js` into the page and runs
    the axe rules of the enabled checks of the rule (`imageAlt` is `image-alt`). Each element that fails
    is an issue on the main resource, with its selector as locator and its HTML as data, cut to 2000
    characters, the limit of `AxeInspector`.
  - **Page weight** (`contentgovernance:pageWeightRule`): the size of the page is the sum of the resource
    timings of the page, the document included (`transferSize`, or `encodedBodySize` for a resource from
    the cache). Over `maxBytes`, it is a `tooHeavy` issue with `totalBytes` and `requests`.
  - A rule of another type, a rule that throws, or a page that does not render, with a status of 400 or
    more, is reported as failed and keeps its issues. A rule with more issues than the 1000 that
    `ForeignRunner` accepts is reported as failed too.
- When `submitForeignIssues` refuses the issues, the panel shows the error and waits for the server half
  only.
- `axe-core` 4.14.1 (MPL-2.0) is a dev dependency: Vite bundles it as a separate chunk, which loads at the
  first audit only.
- The panel needs no new query of content governance, and the Java is unchanged.

Declined:

- **The panel docked beside the page of Page Builder**, as v1 does (`useDock`). The fixed column covers
  the right of the header and of the page, with less code.
- **A panel registry for the tabs of other modules**, as v1 has (`contentGovernancePanel`). The panel has
  one view, and no module adds one yet.
- **Running axe-core on the frame of Page Builder.** That frame holds the markup of edit mode, such as the
  boxes of the areas, so its issues are not those of the page that a visitor sees.
- **The axe-core texts in the interface language.** A stored issue holds no text
  ([015](015-every-text-is-translated.md)): the messages come from the inspector, so the browser needs no
  locale of axe-core.
- **Waiting for both halves before the list shows anything new.** The list refreshes once, at the end of
  the audit, which is enough for a first panel.

Open:

- The panel does not show the selector of an axe issue, so the issues of one check read the same. The
  issue should point to its element ([007](007-issues-trace-back-to-content.md)), part 4.
- The panel covers the actions on the right of the header, the search and the preview, while it is open.
- The panel does not show an audit that another tab or another contributor started, nor whether the
  stored issues are relevant, outdated or not audited ([016](016-issues-are-relevant-until-their-inputs-change.md)).
- The weight counts what the page loads before its `load` event. A resource of another origin without
  `Timing-Allow-Origin` counts as 0 bytes.
- An audit that a closed panel leaves runs on: its server half stores its issues, and its foreign half
  expires with no issues.
- The checks have no label, and a rule shows its English label to a French reader, as in
  [027](027-the-first-ui-lists-the-issues-of-a-site.md).

## The original

v1 adds an action with the target `headerPrimaryActions:890` (`init.jsx`), whose component reads the path
and the language of jContent from Redux, and opens a non-modal `<dialog>` in a portal under `document.body`,
docked beside the frame of Page Builder. The drawer runs its checks on a preview iframe of
`/cms/render/default/<language><path>.html`, injects `axe.min.js` into it from the module, and reads the
weight of the page from its resource timings (`checks/axe.js`, `checks/pageMeasure.js`). It posts the
whole audit at the end (`saveAudit`, [009](009-foreign-issues-are-bound-to-an-audit.md)).

## Why

A contributor audits the main resource that they edit, where they edit it. The header of jContent is where
v1 put its button, so a v1 user finds it in the same place. The rendered page in an iframe is what a visitor
gets, and its own window gives axe-core and the resource timings the right document.
