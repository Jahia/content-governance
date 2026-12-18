# 016 — Stored issues are relevant until their content or their groups change

**Status:** accepted (2026-12-08), the aggregated date of change found (2026-12-09); revised by
[045](045-the-api-rates-and-the-browser-presents.md): the API rates the state; by
[057](057-the-panel-reads-quietly.md): the chip Outdated is grey; revised (2026-12-16): Last audit is the stamp the
state compares, the oldest half, read from `ContentGovernanceMainResource.lastAudit`; merges 037 (2026-12-16); revised
(2026-12-16): Relevant reads "Audited"; how to read the aggregated date is open

## Decision

The issues of an audit are stored ([013](013-issues-are-the-current-state.md)), and they describe the main resource
as it was when the audit ran. Each main resource therefore has one of three states:

- **Relevant**: its last audit ran after the last change to the main resource and its content, and after the last
  change to the groups that apply to it.
- **Outdated**: the main resource, one of its content nodes or one of its groups changed after its last audit. Its
  issues still show, marked as outdated.
- **Not audited**: no audit of it is stored.

A contributor reads them as "Audited", "Outdated" and "Not audited". Relevant read "Up to date" until 2026-12-16:
"Audited" says what happened, and the date of the last audit beside it says when.

**The rule of the state.** The API computes it when a reader asks for it
([045](045-the-api-rates-and-the-browser-presents.md)):

- **Not audited**: no stamp is stored.
- Otherwise, the last audit is the latest stamp of each origin, server and foreign, and the oldest of them: the
  start of the oldest half of the last audit (`lastAudit`). Each half keeps its stamp
  ([020](020-a-rule-that-cannot-run-keeps-its-issues.md), [021](021-the-halves-of-an-audit-meet-in-the-store.md)).
  The main resource is **outdated** when its last change comes at or after that start, and **relevant** before it.
- The last change is the latest of two dates:
  - the aggregated date of change of the main resource, in the content language, as the GraphQL API of Jahia
    computes it: `aggregatedLastModifiedDate(language, recursionTypesFilter: {multi: NONE, types: ["jnt:page",
    "jmix:mainResource"]})`. It walks the content of the main resource and stops at sub-pages and at main
    resources, as an audit does.
  - the latest `jcr:lastModified` of the page groups that apply to the site
    ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)). A change to any of them makes every main
    resource of the site outdated.

A change to a content node under the main resource counts as a change to it, even when its own node did not
change. A group that was added, edited or deleted after the audit makes the audit outdated too. An audit is dated
by the time it started ([021](021-the-halves-of-an-audit-meet-in-the-store.md)), so a change made while it runs
makes it outdated.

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

The site audit runs only the site groups, such as a valid sitemap or `robots.txt`, which are simple and cheap.
It does not run the audits of the main resources again. The site view reads their stored issues, and shows their
counts with the state of each main resource ([039](039-the-site-view-is-a-table-of-the-main-resources.md)). From
there, a contributor starts the audit of one main resource at a time. This keeps every page reachable without
loading the server or the contributor's browser with the audit of a whole site.

The store keeps the latest stamp of each main resource, language and origin, from every audit, an audit with no
issue included, and an older stamp while it still holds the issues of a group that failed since
([020](020-a-rule-that-cannot-run-keeps-its-issues.md)). A main resource audited with no issue and one never
audited therefore differ, and the server audit and the foreign audit of a main resource each have their own date,
the time at which the audit started.

Declined:

- **Only the groups that created issues make a main resource outdated.** A group that finds nothing on a page
  today may find an issue after its change, so every group counts.

Open:

- Whether to read `j:aggregatedLastModified` once Jahia stores it.
- Whether a content node that was only moved changes the date. A content node shared by reference does not:
  references are out of the scope of [jahia-private#4164](https://github.com/Jahia/jahia-private/issues/4164).
- A deleted group does not make a main resource outdated: its date is gone with it.
- A site group does not make the site audit outdated: Site audit shows the date of its last audit only.

## The original

The v1 panel shows the latest audit of a page, stored with its date, and v1 keeps the last 10 runs of each
page. Its browser reads the aggregated date of change of the page, stopping at sub-pages, next to its stored audits
(`auditHistory.js`), but no comparison between an audit and the later changes of its page or its rules was found.
v1 uses "freshness" for a different thing: a GEO rule on the age of the content (`LlmsFreshness`, `staleDays` in
`SiteScanServlet`). The GEO site audit walks the whole site.

The first version of v2 planned the site view as a matrix of main resources and checks, and computed the state in
the browser.

## Why

An audit costs time on the server and in the browser, and a main resource audit needs the rendered page in a
browser, so the site audit cannot run every main resource audit again. Stored issues are only useful if the
contributor can tell whether they still describe the page: a fixed issue that still shows, or a new problem that
does not, would make every count of the site audit wrong. The dates exist in Jahia already, so content governance
rates each main resource before Jahia stores the dates it needs.
