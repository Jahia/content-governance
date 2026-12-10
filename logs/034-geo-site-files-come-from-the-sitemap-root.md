# 034 — The GEO site files come from the root URL of the sitemap

**Status:** accepted (2026-12-10)

## Decision

`geoSiteRule` has the site scope. It requests `/robots.txt` and `/llms.txt` at the origin of the
`sitemapIndexURL` property of the site, with the fetcher of the sitemap rule
([024](024-the-sitemap-rule-asks-the-url-the-sitemap-module-publishes.md)).

- `robotsPresent` and `llmsPresent` report `noUrl`, an HTTP status or `unreachable`.
- `namedInRobots` reports a `robots.txt` that names none of the AI crawlers, such as GPTBot or ClaudeBot.

## The original

In v1, `robots.txt` and `llms.txt` are checked by three separate GEO rules.

## Why

The sitemap root URL is the public URL of the site that its administrator sets, and the sitemap rule
already reads it. The server name of a site can be an internal host.

## Open

- A site with no sitemap root URL reports `noUrl`.
