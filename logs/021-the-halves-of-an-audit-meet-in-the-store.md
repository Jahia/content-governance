# 021 — The two halves of a main resource audit run apart and meet in the store

**Status:** accepted (2026-12-09); the running audits revised by
[045](045-the-api-rates-and-the-browser-presents.md) (2026-12-11): a later start expires the running audit it
replaces; revised (2026-12-16): the server half reads the content in the session of the contributor, as
[067](067-the-server-renders-the-page-as-the-contributor-in-preview.md) renders the page; implemented (2026-12-16);
the cluster decided, implemented and verified on a 2-node cluster of Jahia 8.2.2.9 (2026-12-16)

## Decision

A main resource audit has two halves: the server rules, which content governance runs, and the foreign rules,
which the browser runs ([009](009-foreign-issues-are-bound-to-an-audit.md)). Neither half waits for the other:

1. `auditPage` checks the edit right of the contributor, opens the foreign audit, records the server half, and the
   foreign half when the audit has foreign rules, as running audits in the store, queues the server half, and returns at once with the audit id, the token and the
   foreign rules.
2. The server half runs in the background and stores its issues. At the same time, the browser runs the foreign
   rules and submits their issues (`submitForeignIssues`).
3. Each half stores its issues under a stamp with the same audit id, which ends its running audit.
4. The client reads `mainResource { auditState(auditId) }` until it is no longer `RUNNING`
   ([045](045-the-api-rates-and-the-browser-presents.md)). The order in which the halves end does not matter.

The details:

- **The store knows the running audits.** It keeps one running audit per main resource, language and origin. A
  later start replaces it, and the issues of the same audit end it (`IssueStore.start`, `findRunning`). A running
  audit expires with its foreign audit. After that, a reader no longer shows it as running, so a server that
  stopped or a tab that closed leaves no audit that runs forever. The site view shows the running audits of each
  row. Since [045](045-the-api-rates-and-the-browser-presents.md) (2026-12-11), the store keeps one live running audit per main resource, language and
  origin: a later start expires the one it replaces at its start instead of deleting it, so its audit reads as
  lost, and an expired running audit stays a day.
- **The newer audit wins.** The store ignores the issues of an audit that started before the stored audit of its
  main resource, language and origin, whichever ends last (`IssueStore.replace`). Two audits of one main resource
  may still run at once, and the work of the older one is lost. Refusing a second audit while one runs was
  declined (2026-12-09): a server half can outlive the expiry of its running audit, so the race stays, and a tab
  closed in the middle of an audit would block the main resource until the audit expires.
- **Both stamps take the time at which the audit started**, not the time at which its issues were stored. A
  change made while the audit runs is then later than the stamp, so it makes the issues outdated
  ([016](016-issues-are-relevant-until-their-inputs-change.md)), which is true.
- **The server half reads as the contributor** (2026-12-16), in the session that renders the page
  ([067](067-the-server-renders-the-page-as-the-contributor-in-preview.md)), after their edit right was checked on
  the main resource. The content they cannot read is out of the audit, so its issues from the server half are
  replaced by a run without them, a false pass ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)).
  The developer accepts it: an audit must not leak to a contributor what they cannot read, through an issue,
  its message or its target.
  The targets of internal links are still checked in a system session
  ([033](033-links-and-translations-read-the-repository.md)). A main resource the contributor can no longer read
  fails the server groups, which keep their issues.
- **A server half that cannot run at all** stores a stamp that lists all its rules as failed
  ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)). A main resource removed while its server half waits
  is purged from the store once more instead: the removal listener purged it first, and a stamp would outlive it.
- **At most 8 server halves wait or run at once, on 2 threads.** Beyond that, `auditPage` refuses with an
  error, and the client tries again later. An audit of many rows then cannot overload the server.
- The node audit stays synchronous: it is fast and stores nothing
  ([008](008-content-editor-audits-draft-values.md)). The site audit stays synchronous too, until the site
  rules turn out to be slow.

- **On a cluster, the foreign audits and the queue of the server halves stay in the memory of the Jahia node
  that received `auditPage` (2026-12-16).** Jahia keeps the user in the HTTP session and replicates no
  session, so an authoring cluster needs sticky sessions anyway: moving the foreign audits to the running
  table would buy nothing that Jahia does not already require. The running audits are in the store, so every
  node shows them. A restart, a redeploy or a failover loses the audits in progress: a foreign half takes
  about 2 seconds, so the contributor audits again. A submission to a node that does not hold its foreign
  audit expires the running audit of its user, so the panel does not wait for it. A node checks that a main
  resource still exists after a refresh of its session, so it sees a removal made on another node. The limit
  of 8 server halves applies per node, and each node reaches the hosts of the link checks with its own proxy
  settings.

- **A reader sees the stored issues of a main resource, whoever audited it (2026-12-16).** That includes the
  issues of content that the reader cannot read, with their data, such as a matched text: the developer
  accepts it. Only the audit of a contributor reads as that contributor.

## The original

v1 runs the whole audit from the browser. The browser calls the check of the server
(`ContentGovernanceCheckPage`), runs its own checks, and posts the whole result (`saveAudit`,
[009](009-foreign-issues-are-bound-to-an-audit.md)). To tell whether a result is outdated, v1 compares the
aggregated date of change of the page with a timestamp of the browser.

The first version of content governance 2 ran the server rules inside `auditPage` and returned their issues.
The browser waited for them before it started the foreign rules, each half was stamped when its issues were
stored, and the server rules read the content in the session of the contributor.

## Why

The two halves take different times, and the browser, which renders the page, is often the slower one. When
the halves run apart, a contributor sees the issues of each half as soon as it ends. The store is the one place
that both halves, the panel and the site view read. The stamp at the start is what makes a change during the
audit visible.
