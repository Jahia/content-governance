# 033 — Links and translations read the repository; external links are bounded

**Status:** accepted (2026-12-10)

## Decision

- `linksRule` reads the links of the rich texts and the `j:url` and `j:linknode` properties.
  - An internal link resolves through a system session, in `default` and in `live`: missing, not
    published, or found.
  - A link to a host of the site, such as `http://<server name>/...`, is a hard-coded URL.
  - An `http:` resource on the page is mixed content.
  - An external link is checked with `HEAD`, then `GET` on 405 or 501, with no redirect, a timeout of
    5 seconds, 4 threads and at most 50 URLs per audit. The setting `checkExternalLinks` turns it off.
  - A request never goes to a private, loopback or link-local address.
- `translationsRule` compares the translations of each subject that has at least one with the active
  languages of its site.

## The original

In v1, the broken links, hard-coded URLs, mixed content and missing translations are separate rules.

## Why

- The repository says whether a page exists and is published, with no request.
- The bounds keep a node audit short. The address check stops a contributor from making the server request
  an internal address.

## Open

- The external requests run in the synchronous node audit too.
