---
# Allowed version bumps: patch, minor, major
content-governance: minor
---

The drawer no longer shows the preview of the page by default. A new key of `org.jahia.community.contentgovernance.drawer.cfg`, `SHOW_PREVIEW` (default `false`), shows it again. Hidden, the page still loads behind the results, so the checks of the browser measure it as before; **Highlight** marks an item in the page that Page Builder shows, and is not offered elsewhere. `SHOW_PREVIEW_BUTTON` acts only where the preview shows. A server that already has its own copy of the file keeps it: add `SHOW_PREVIEW=true` to it to show the preview.
