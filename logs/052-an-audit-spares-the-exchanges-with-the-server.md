# 052 — An audit spares the exchanges with the server

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md); revised (2026-12-16): the open point of the labels
is settled by `ContentGovernanceTarget.node`, null for a node that is gone

## Decision

The panel limits the number of its exchanges with the server, to spare it. What one step of an audit asks the
server goes in one request, rather than one request for each item.

- **The paths of the markers** of one audit become uuids in one request, whatever paths name no node. A path
  that names no node, such as the `/virtualArea/menu` of Luxe, gives no uuid and does not fail the request.

Open:

- No other step of an audit sends one request for each item. Three exchanges could still be spared:
  - The labels of the nodes of the issues come from one `nodesById` (`loadNodeLabels`), which fails as a whole
    when one node is gone: then no node of the panel has a label. The aliases of the paths would keep the
    others.
  - `contentInInitialHtml` of the GEO page rule fetches the preview again, which the hidden frame has just
    loaded: the server answers the page twice for each audit.
  - The hidden frame loads every asset of the preview: 75 requests on Digitall home, 39 on the Luxe blog,
    some of which the cache of the browser may answer.
- The end of an audit is polled every 2 seconds. It took one query on each audit measured below.

## Implemented (2026-12-11)

- **One query of aliases.** `nodesByPathQuery(count)` of `panel.gql.ts` builds the query
  `ContentGovernanceNodesByPath` with one `nodeByPath` for each path: `n0` reads `$p0`, `n1` reads `$p1`, and
  so on, each with the `uuid` of the node. `nodeUuids` of `auditMainResource.ts` sends it once for the paths of
  the audit, and keeps the uuid of each field that is not null.
- **A path that names no node.** On Jahia 8.2.2, its field is null and the answer adds an error,
  `javax.jcr.PathNotFoundException: /virtualArea/menu`, while the other fields keep their node. With its
  default error policy, the Apollo client of jContent rejects an answer that carries an error, data
  included, so the query sets `errorPolicy: "ignore"`. It sets `fetchPolicy: "no-cache"` too: the aliases
  change with each audit and have no place in the cache.
- The document is built at run time, so gql.tada cannot type it: `nodesByPathQuery` declares the type of its
  result, `NodesByPath`. `NODES_BY_PATH_QUERY` and `NODE_BY_PATH_QUERY` are gone.

Measured on 2026-12-11 on Jahia 8.2.2 and jContent 3.8.2, from the panel in jContent: every request that the
browser sends from the click on Audit until the panel has loaded the new issues, before and after.

| Page              | Requests | Of the hidden frame | GraphQL requests of the panel | GraphQL operations of the panel | Paths: requests, operations |
| ----------------- | -------- | ------------------- | ----------------------------- | ------------------------------- | --------------------------- |
| Digitall home     | 86 → 86  | 76                  | 6 → 6                         | 6 → 6                           | 1, 1 → 1, 1 (28 paths)      |
| Digitall About    | 57 → 56  | 47                  | 6 → 6                         | 6 → 6                           | 1, 1 → 1, 1 (2 paths)       |
| Digitall newsroom | 56 → 57  | 47                  | 6 → 6                         | 6 → 6                           | 1, 1 → 1, 1 (6 paths)       |
| Luxe blog         | 51 → 50  | 40                  | 7 → 6                         | 16 → 6                          | 2, 11 → 1, 1 (10 paths)     |
| Luxe home         | 55 → 54  | 44                  | 7 → 6                         | 20 → 6                          | 2, 15 → 1, 1 (14 paths)     |

- The Apollo client of jContent batches the operations sent within a few milliseconds into one HTTP request.
  Before, on Luxe, the browser sent `nodesByPath`, which failed, then one request that carried one
  `nodeByPath` for each path: 10 operations on the blog. A batch can also carry an operation of jContent,
  such as `getCurrentUser`, which moves the count of requests by one either way.
- On Digitall home, the 86 requests are the preview and its 75 assets in the hidden frame, 6 GraphQL requests
  of the panel (`AuditPage`, `NodesByPath`, `SubmitForeignIssues`, `AuditState`, `MainResource` and `Nodes`
  for the labels), the edit frame, the preview fetched again for `contentInInitialHtml`, the chunk of
  axe-core, which a session loads once, and `getCurrentUser` of jContent. The page of Luxe adds a GraphQL
  request of its own in the hidden frame.
- 052 alone moved no issue: the same node for each of the 119 issues of an element of the 5 pages.
  [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md) then moved 22.

## The original

v1 runs its rules in the browser and sends no paths to resolve.

## Why

[048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md) resolves the paths with `nodesByPath`, which
fails as a whole when one path names no node. The browser then asks for each path alone: on every page of
Luxe, whose menu carries the marker `/virtualArea/menu`, about 10 queries for one audit.
