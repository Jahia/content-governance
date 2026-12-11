# 016 — Stored issues are relevant until their content or their rules change

**Status:** accepted (2026-12-08), the site view added the same day, its rows extended to every main resource, the aggregated date of change found (2026-12-09); how to read it is open

## Decision

The issues of an audit are stored ([013](013-issues-are-the-current-state.md)), and they describe the page
as it was when the audit ran. Each page therefore has one of three states:

- **Relevant**: its last audit ran after the last change to the page and its content, and after the last
  change to the rules that apply to it.
- **Outdated**: the page, one of its content nodes or one of its rules changed after its last audit. Its
  issues still show, marked as outdated.
- **Not audited**: no audit of it is stored.

A change to a content node under the page counts as a change to the page, even when the page node itself did
not change. A rule that was added, edited or deleted after the audit makes the audit outdated too. An audit
is dated by the time it started ([021](021-the-halves-of-an-audit-meet-in-the-store.md)), so a change made
while it runs makes it outdated.

The aggregated date of change of a page, as of December 2026:

- Jahia updates `jcr:lastModified` on the nearest node with `mix:lastModified` and stops there. A translation
  node or a content node takes the change, and the page node keeps its own date.
- The GraphQL API of Jahia computes the aggregated date when it is read: `aggregatedLastModifiedDate` walks
  the descendants of a node and returns the latest `jcr:lastModified`, stopping at sub-pages unless a filter
  says otherwise (`GqlJcrNodeImpl` in graphql-core). v1 reads it this way. It does not stop at main resources
  by default, and its cost grows with the content of the page.
- Jahia does not store it yet.
  [jahia-private#4164](https://github.com/Jahia/jahia-private/issues/4164), open with the milestone Jahia
  8.2.4.0, stores `j:aggregatedLastModified`, `j:aggregatedLastModifiedBy`, `j:aggregatedLastPublished` and
  `j:aggregatedLastPublishedBy` on pages, main resources and content folders. `LastModifiedListener` sets them
  on the first such parent of a changed node, so the date stops at the nearest page or main resource, as an
  audit does. References are out of its scope. The spike is the draft
  [jahia-private#3883](https://github.com/Jahia/jahia-private/pull/3883), and
  [jahia-private#5213](https://github.com/Jahia/jahia-private/issues/5213) was closed as its duplicate. The
  need came from the `lastmod` date of the sitemap ([sitemap#257](https://github.com/Jahia/sitemap/issues/257)).

The site audit runs only the site rules, such as a valid sitemap or `robots.txt`, which are simple and
cheap. It does not run the audits of the main resources again. The site view reads their stored issues, and
shows their counts and their list with the state of each main resource. From the list, a contributor starts
the audit of one main resource at a time. This keeps every page reachable without loading the server or the
contributor's browser with the audit of a whole site.

The site view is a matrix: one row for each main resource of the site, pages included, and one column for
each rule of the site and each of its enabled checks. A cell counts the issues of its main resource and
check, with the severity that the rule gives the check now. A main resource such as a blog post or a news
item has its own row, as a page does: the audit of a page stops at the main resources under it.

- **Rows** come from one JCR query of the pages and main resources of the site, in the session of the
  reader, one page of rows at a time, ordered by creation date. Every main resource shows, audited or not,
  and a reader sees only those they can read. The JCR-SQL2 of Jahia has no `UNION`, so the query selects
  `nt:base` and lists `jnt:page`, every primary type that extends `jmix:mainResource`, and the mixin itself.
  It reads the types from the registry at each call, so a module that adds a type adds its rows.
- **Cells** come from the store, which returns the issues of the main resources of one page of rows at once.
  A rule that could not run in the latest audit marks its cell and its issues as possibly outdated
  ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)).
- **Columns** come from the rules of the site: a column with no issue still shows, as a check that passes.
- **The state** of a row comes from its stamps. The store keeps the latest stamp of each main resource,
  language and origin, from every audit, an audit with no issue included, and an older stamp while it still
  holds the issues of a rule that failed since ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)). A main resource audited with no
  issue and one never audited therefore differ, and the server audit and the foreign audit of a main
  resource each have their own date, the time at which the audit started. A row also shows its running audits
  ([021](021-the-halves-of-an-audit-meet-in-the-store.md)).

Open:

- Whether to read `j:aggregatedLastModified` once Jahia stores it, and to compute the date on read until
  then, stopping at pages and main resources as the audit does.
- Whether a content node that was only moved changes the date. A content node shared by reference does not:
  references are out of the scope of [jahia-private#4164](https://github.com/Jahia/jahia-private/issues/4164).
- Whether a change to the rules makes every page of the sites they apply to outdated, or only the pages
  where the changed rule created issues or could create them.

## The original

The v1 panel shows the latest audit of a page, stored with its date, and v1 keeps the last 10 runs of each
page. No comparison between an audit and the later changes of its page or its rules was found. v1 uses
"freshness" for a different thing: a GEO rule on the age of the content (`LlmsFreshness`, `staleDays` in
`SiteScanServlet`). The GEO site audit walks the whole site.

## Why

An audit costs time on the server and in the browser, and a main resource audit needs the rendered page in a
browser, so the site audit cannot run every main resource audit again. Stored issues are only useful if the contributor can
tell whether they still describe the page: a fixed issue that still shows, or a new problem that does not,
would make every count of the site audit wrong.
