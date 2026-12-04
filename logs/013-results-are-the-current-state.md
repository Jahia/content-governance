# 013 — Stored results are the current state of the site, not a history

**Status:** accepted (2026-12-04); the storage is open

## Decision

Storing results lets a contributor see the state of a site without running every rule on every page
again. So the store keeps the latest result of each rule on each target, and no history.

- An explicit audit run stores its results: the drawer on a page, or a site scan.
- The live checks of Content Editor ([008](008-live-checks-run-on-the-server.md)) are never stored.
- A save stores nothing.
- A run targets a main resource: a `jnt:page`, or a node of a type that extends `jmix:mainResource`.

Open: JCR nodes under the main resource, or a custom database table. We prototype both behind one store
interface and compare them.

Measuring progress over time is a future feature ([future ideas](future-ideas.md)).

## The original

`AuditHistoryService` writes with a system session under `/sites/<key>/content-governance/audits/<language>/<page identifier>`.
The page node holds a summary of the latest audit. Each audit is a `run-<millis>` child holding the whole
results as one JSON string, and a page keeps its last 10 runs. Manual runs keep their own last 10 per
subdomain. GEO scans, BotRank citations and site-rule runs each have their own store.

## Why

The need is the current state. A history multiplies the volume and shapes the store around runs instead of
rules and targets.
