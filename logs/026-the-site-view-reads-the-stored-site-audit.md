# 026 — The site view reads the stored site audit

**Status:** accepted (2026-12-09)

## Decision

- The site audit keeps storing the issues of the site rules under the site node, with its stamp
  ([016](016-issues-are-relevant-until-their-inputs-change.md)).
- The `site(siteKey, language)` query reads them back: the latest site audit and its stored issues. The site
  view shows them apart from the rows, with the date of the audit and a way to run it again.
- The query returns the type of a row, `ContentGovernanceMainResource`, although a site is not a main resource.

Declined:

- **Running the site rules each time the site view opens, and storing nothing.** The results would always be
  fresh, but every opening would send the requests of the site rules again: 363 ms for the sitemap of Digitall,
  up to 15 s for a URL that does not answer, and more with each new site rule. The date of the last run would
  be lost too.
- **`mainResource(path)` accepting the site node.** It needs no new query, but it calls a site a main resource
  in the API, and the rows of the site view still leave it out.
- **Leaving the stored site issues unread.** The store would keep data that no one reads.

Open:

- The input of a site rule is outside Jahia, such as the sitemap that a server answers. No change in Jahia
  makes its issues outdated, so the date of the audit is the only hint that they may be stale.
- The site audit runs synchronously and records no running audit, so a reader does not see it while it runs.

## The original

How v1 shows the results of its site audits was not verified.

## Why

The issues of the site rules answer the same question as the rows: what is wrong now, and since when. Storing
them makes the site view cost no request when it opens, and keeps the date that tells whether to run them
again.
