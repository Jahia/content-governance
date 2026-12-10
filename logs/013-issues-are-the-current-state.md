# 013 — Stored issues are the current state of the site, not a history

**Status:** accepted (2026-12-04), storage decided (2026-12-09)

## Decision

Storing issues lets a contributor see the state of a site without running every rule on every page again.
So the issue store keeps the latest issues of each rule on each target, and no history.

- An audit that a contributor starts stores its issues: a main resource audit from the panel or from a row
  of the site view, or a site audit.
- The node audits of Content Editor ([008](008-content-editor-audits-draft-values.md)) are never stored.
- A save stores nothing.
- A main resource audit targets a main resource: a `jnt:page`, or a node of a type that extends `jmix:mainResource`.

The storage: JCR nodes under the main resource and database tables were compared behind one issue store
interface, and the database won (2026-12-09). The store is a set of tables in the database of Jahia
([025](025-the-issue-store-is-a-set-of-tables-in-the-jahia-database.md)).

Measuring progress over time is a future feature ([future ideas](future-ideas.md)).

## The original

`AuditHistoryService` writes with a system session under `/sites/<key>/content-governance/audits/<language>/<page identifier>`.
The page node holds a summary of the latest audit. Each audit is a `run-<millis>` child holding all its
issues as one JSON string, and a page keeps its last 10 audits. Manual audits keep their own last 10 per
subdomain. GEO site audits, BotRank citations and site rules each have their own store.

## Why

The need is the current state. A history multiplies the volume and shapes the store around audits instead
of rules and targets.
