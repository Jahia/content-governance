# 009 — Foreign issues are bound to a server-issued audit

**Status:** accepted (2026-12-04), revised (2026-12-09)

## Decision

Threat model: only trusted users (with edit rights) can submit issues, so the risk is close to none. The
server checks that the issues are well formed and come from the user it issued the foreign audit to:

- The server opens a foreign audit (id, user, page version, the uuids of the foreign rules it expects, start
  time) when the main resource audit starts, and returns a token at once
  ([021](021-the-halves-of-an-audit-meet-in-the-store.md)). The page version is the `jcr:lastModified` of the
  main resource node only: a change to a translation or to a content node during the audit does not reject its
  issues. The stamp at the start time makes them outdated instead
  ([016](016-issues-are-relevant-until-their-inputs-change.md)). The audit keeps no rule and no inspector: when the issues arrive, the server loads the
  rules again and validates with the inspectors installed then, so an update or a removal during the audit
  takes effect at once.
- The foreign runner accepts issues for that audit only, from that user, before the audit expires, for the
  rules it expects.
- The browser reports every rule of the audit as ran or as failed, and the server rejects a submission that
  leaves one out. A rule that the browser skipped then cannot erase its issues as if it had passed
  ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)).
- The audit closes once its issues are stored. When the store fails, the audit stays open, and the browser
  can submit again.
- The inspector of each foreign rule validates the shape of the issues reported for it. Foreign rules then
  have an OSGi presence, like the other rules.
- Each issue records whether it came from the server or from a foreign audit, and who ran it.

A headless browser on the server would make the issues of a browser authoritative. It is not an option.

## The original

The browser posts the whole audit as JSON (`saveAudit`, at most 1,000,000 characters). The server keeps the
known tab keys (`a11y seo vitals readability ecodesign links jahia`), computes the counts itself and stores
the JSON. It checks the caller's access, but nothing binds the audit to a request it issued.

## Why

Constraint 2 of the brief. The token and the validation cover the real threat model at little cost.
