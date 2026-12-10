# 024 — The sitemap rule asks for the URL that the sitemap module publishes

**Status:** accepted (2026-12-09), verified on Jahia 8.2.2.9 with sitemap 5.6.0-SNAPSHOT

## Decision

- The sitemap inspector requests `<root>/sitemap.xml`, where `<root>` is the `sitemapIndexURL` property that the
  sitemap module of Jahia stores on the site (mixin `jseomix:sitemap`). An administrator sets it in the sitemap
  settings of the site, as the public root URL of the site: scheme, host, port and context path, sometimes
  `/sites/<siteKey>`. The sitemap module answers any path that ends with `/sitemap.xml` with the sitemap index.
- A site without that property, or with a value that is not an absolute `http` or `https` URL, gets the issue
  `invalidSitemap` with `problem: noUrl`, and the inspector sends no request.
- The URL that the inspector built before, `http://<j:serverName>:8080/sitemap.xml`, is dropped. Its scheme and
  port were those of the lab, and it left out the context path.

Declined:

- Requesting Jahia on the loopback address, as `/sites/<siteKey>/sitemap.xml`. The sitemap module picks the
  site by the server name before the path, so `localhost` can answer with the sitemap of another site, and a
  job has no request to learn the local port from.
- Rendering the sitemap in the JVM, as the job of the sitemap module does with a mocked request. It is much
  more code, and it does not check what a search engine reads.

Measured on 2026-12-09, on the cg2-db lab: Digitall with the root `http://localhost:8080` passes, with one
request of 363 ms; Luxe without a root gets `noUrl`.

Accepted as they are (2026-12-09):

- The server requests a URL that a site administrator writes, and the issue tells whether it answered and
  with which status. Only `http` and `https` are accepted; the hosts are not restricted.
- A server that cannot reach its own public URL, because of a proxy or a firewall, reports the sitemap as
  unreachable.

## The original

How v1 requests the sitemap was not verified.

## Why

The root URL of the sitemap module is the one URL that the site publishes for its sitemap, and that it gives
to search engines. A URL built from the server name guesses the scheme, the port and the context path, and
the guess fails as soon as Jahia is behind a proxy or under a context path.
