# 067 — The server renders the page as the contributor, in preview

**Status:** accepted (2026-12-16); implemented (2026-12-16), verified on Jahia 8.2.3.7 and 8.2.2.9 with Digitall
and Luxe; Links and Translations read as the contributor too (2026-12-16)

## Decision

- **One render for each main resource audit.** When an enabled group reads the rendered page, the server
  audit renders the main resource once, through `RenderService`, with the page template, and every such group
  reads the same HTML. No render runs when no group needs it.
- **In preview, as the contributor.** The render reads the `default` workspace in preview mode, in the
  language of the audit, with the session of the contributor who started the audit, so their permissions
  apply. Its URLs take the scheme, host, port and context path of their request.
- **A failed render fails its groups.** A redirect, a missing template or an error marks the groups that read
  the page as failed; the other groups run.
- **jsoup parses the HTML.** The module embeds it; the homemade parser goes.

## The original

The server inspectors read the properties of the content, and only the browser saw the rendered page.

## Why

"We check what clients actually see, not what they might see" ([063](063-jahia-ships-one-rule-per-rule-type.md)). A
lab on Jahia 8.2.4 rendered the Digitall home page on the server almost byte for byte as its preview over HTTP, the
head whole, in 30 to 80 ms once warm. The preview HTML cache applies to live only, so a render of a draft is never
stale. A second lab on Jahia 8.2.3.7 rendered Digitall, in JSP, and Luxe, in JavaScript modules, with the head of
each page as its preview, server-side GraphQL included. Jahia offers no API that renders a page outside a request;
its own sitemap and javascript-modules modules build a request too. A request from the server to the preview over
HTTP would need the contributor's credentials. A render in preview carries its quirks, such as the "Preview - "
title of Digitall, as the browser checks already do. The developer, a lead, approved jsoup; Jahia exports none, so
the bundle embeds it.
