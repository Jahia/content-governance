# 032 — The checks of the rendered page run in the browser

**Status:** accepted (2026-12-10); verified on Jahia 8.2.2 with the Digitall About page; revised by
[048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md): the issues of an element find their node; revised
by [067](067-the-server-renders-the-page-as-the-contributor-in-preview.md): SEO and the checks of the GEO page run
on the server, on the rendered page

## Decision

The checks that need the page as a visitor gets it are foreign checks
([009](009-foreign-issues-are-bound-to-an-audit.md)): `axeRule`, `pageHtmlRule`, `seoTagsRule`,
`templateLabelsRule`, `ecodesignRule` and `geoPageRule`.

- `runForeignRules.ts` loads the render URL once in an offscreen frame and gives each rule a `Page`: the
  window, the document, the URL, the language read from the URL, and the main resource.
- Each rule type has one module under `src/javascript/panel/checks/`. A check of an element carries a CSS
  path as `selector`. A check of the page carries none.
- `geoPageRule` fetches the URL again and counts the words of the HTML that the server sends, before any
  script runs.
- `ecodesignRule` reads the Resource Timing entries of the frame and the images of the document. The hidden frame
  holds 10,000 Resource Timing entries, so a heavy page is measured whole; every foreign group keeps its first 100
  issues per check ([070](070-a-long-list-keeps-its-first-issues.md)).
- Each foreign inspector declares the shape of the issues of each check in `ForeignShape`: a selector or
  none, the data keys, the numeric keys and the problems. It refuses any other issue, and a measure under
  the setting of the rule.

## The original

In v1, these checks are rules of the accessibility, SEO, health, ecodesign and GEO families, each with its own runner.

## Why

- The browser of the contributor renders the page with the templates, the scripts and the session, as a
  visitor sees it. The server would need a headless browser.
- The inspector validates every issue that the browser sends, as for axe
  ([020](020-a-rule-that-cannot-run-keeps-its-issues.md),
  [021](021-the-halves-of-an-audit-meet-in-the-store.md)).

## Open

- The frame renders the preview, `/cms/render/default`, so the timings and the tags can differ from the live
  site, which may differ in its cache and its scripts. [048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)
  keeps the preview.
- The panel passes no language: it is parsed from the render URL.
