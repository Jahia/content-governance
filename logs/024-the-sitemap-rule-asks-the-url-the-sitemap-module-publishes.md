# 024 — The site group reads the URLs that the sitemap module publishes

**Status:** accepted (2026-12-09), verified on Jahia 8.2.2.9 with sitemap 5.6.0-SNAPSHOT; the hosts revised by
[068](068-the-module-uses-libraries-and-needs-jahia-8-2-2-9.md): Jahia decides which hosts a request reaches; merges
034 (2026-12-16)

## Decision

The site group, `contentgovernance:site` "Sitemap and AI search" ([063](063-jahia-ships-one-rule-per-rule-type.md)),
runs in the site audit. Its inspector requests three files of the public URL of the site.

- **The sitemap.** The inspector requests `<root>/sitemap.xml`, where `<root>` is the `sitemapIndexURL` property
  that the sitemap module of Jahia stores on the site (mixin `jseomix:sitemap`). An administrator sets it in the
  sitemap settings of the site, as the public root URL of the site: scheme, host, port and context path, sometimes
  `/sites/<siteKey>`. The sitemap module answers any path that ends with `/sitemap.xml` with the sitemap index.
- A site without that property, or with a value that is not an absolute `http` or `https` URL, gets the issue
  `invalidSitemap` with `problem: noUrl`, and the inspector sends no request.
- **`robots.txt` and `llms.txt`.** The inspector requests `/robots.txt` and `/llms.txt` at the origin of
  `sitemapIndexURL`, with the same fetcher.
  - `robotsPresent` and `llmsPresent` report `noUrl`, an HTTP status or `unreachable`.
  - `namedInRobots` reports a `robots.txt` that names none of the AI crawlers, such as GPTBot or ClaudeBot.

Declined:

- Requesting Jahia on the loopback address, as `/sites/<siteKey>/sitemap.xml`. The sitemap module picks the
  site by the server name before the path, so `localhost` can answer with the sitemap of another site, and a
  job has no request to learn the local port from.
- Rendering the sitemap in the JVM, as the job of the sitemap module does with a mocked request. It is much
  more code, and it does not check what a search engine reads.
- A URL built from the server name, `http://<j:serverName>:8080/sitemap.xml`. Its scheme and port were those of
  the lab, and it left out the context path.

Measured on 2026-12-09, on the cg2-db lab: Digitall with the root `http://localhost:8080` passes, with one
request of 363 ms; Luxe without a root gets `noUrl`.

Accepted as they are (2026-12-09):

- The server requests a URL that a site administrator writes, and the issue tells whether it answered and
  with which status. Only `http` and `https` are accepted. The requests go through the HTTP client of Jahia, which
  decides which hosts they reach ([068](068-the-module-uses-libraries-and-needs-jahia-8-2-2-9.md)).
- A server that cannot reach its own public URL, because of a proxy or a firewall, reports the sitemap as
  unreachable.

## The original

How v1 requests the sitemap was not verified. In v1, `robots.txt` and `llms.txt` are checked by three separate
GEO rules.

## Why

The root URL of the sitemap module is the one URL that the site publishes for its sitemap, and that it gives
to search engines. A URL built from the server name guesses the scheme, the port and the context path, and
the guess fails as soon as Jahia is behind a proxy or under a context path. The server name of a site can also be
an internal host.
