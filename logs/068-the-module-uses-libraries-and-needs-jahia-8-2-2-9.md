# 068 — The module uses libraries, and needs Jahia 8.2.2.9

**Status:** accepted (2026-12-16); implemented (2026-12-16)

## Decision

- **No homemade library.** The module uses the JDK, the browser, a package that Jahia exports, a dependency it
  already has, or a battle-tested library, never its own parser, template engine, escaping or URL handling.
- **ICU4J formats the messages.** The bundles take named arguments and CLDR plurals,
  `{value, plural, one {# mot} other {# mots}}`, through the `com.ibm.icu.text` package that Jahia exports, so
  French counts 0 and 1 in the singular. Numbers take the format of the language, such as "1 234 Ko".
- **Jahia 8.2.2.9 at least.** The module needs the latest published 8.2.2 release, and not 8.2.3, so that it
  can use the HTTP client of Jahia with its SSRF protection, which 8.2.2.8 adds.
- **The literals of the Pages table are checked, not escaped.** Only numbers, check ids of letters and digits,
  and group UUIDs in their canonical form become literals of its `CASE`; any other value is refused.
- **Jahia decides which hosts the link checks reach.** The module keeps no address check of its own. With
  `jahia.httpClient.blockInternalAddresses=false`, the default, it checks links to intranet and private
  addresses; when an admin sets it to `true`, Jahia refuses them on every hop and the link is "not checked".

## The original

The module supported Jahia 8.2.2.0. A regular expression over `ChoiceFormat` filled the messages, and the
store escaped the literals of the `CASE` by hand. The module also held a homemade HTML parser, which
[067](067-the-server-renders-the-page-as-the-contributor-in-preview.md) replaced with jsoup.

## Why

The developer, a lead: "always avoid home-rolled libraries". A homemade parser or formatter carries the edge
cases that a library already solved, such as HTML entities, quotes in a message or the plural rules of a
language. Jahia exports ICU4J 67.1 in every 8.2 release, without a version from 8.2.3, so the module imports
it with no version range and adds no weight; embedding it would add 13 MB. Jahia 8.2.2.11 is tagged but not
public, so 8.2.2.9 is the latest 8.2.2 release a customer can install.
