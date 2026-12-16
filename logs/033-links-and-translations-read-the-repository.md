# 033 — Links and translations read the repository; external links are bounded

**Status:** accepted (2026-12-10); revised by [068](068-the-module-uses-libraries-and-needs-jahia-8-2-2-9.md):
Jahia decides which hosts a link check reaches; merges 031 (2026-12-16); revised (2026-12-16): a missing
translation targets its first missing language

## Decision

- The Links group reads the links of the rich texts and the `j:url` and `j:linknode` properties.
  - A rich text is a property whose definition in the CND has the selector `RICHTEXT`. `TextFields` finds them
    from `jcr:primaryType` and `jcr:mixinTypes` through `NodeTypeRegistry`, so a check needs no list of property
    names.
  - An issue targets the property of the subject in its language, so the panel points to the field.
  - An internal link resolves through a system session, in `default` and in `live`: missing, not
    published, or found.
  - A link to a host of the site, such as `http://<server name>/...`, is a hard-coded URL.
  - An `http:` resource on the page is mixed content.
  - An external link is checked with `HEAD`, then `GET` on 405 or 501, with no redirect, a timeout of 5 seconds, 4
    threads and at most 50 URLs per audit. The setting `checkExternalLinks` turns it off. The HTTP client of Jahia
    decides which hosts it reaches ([068](068-the-module-uses-libraries-and-needs-jahia-8-2-2-9.md)).
- The Translations group compares the translations of each subject that has at least one with the active
  languages of its site.
  - An issue targets the node in the first missing language, in alphabetical order, and its message lists them
    all. Edit opens Content Editor in that language, on an empty form that "Copy a language" fills.

## The original

In v1, the broken links, hard-coded URLs, mixed content and missing translations are separate rules, each with
its own runner.

## Why

- The repository says whether a page exists and is published, with no request.
- A contributor fixes a field, so an issue on the field says where to act. The server reads the field even when
  the page does not show it.
- The bounds keep an audit short.
