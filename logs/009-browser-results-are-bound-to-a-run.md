# 009 — Browser results are bound to a server-issued run

**Status:** accepted (2026-12-04)

## Decision

Threat model: only trusted users (with edit rights) can submit results, so the risk is close to none. The
server checks that the results are well formed and come from the user it issued the run to:

- The server opens an audit run (id, user, page version, the browser rules it expects) and returns a token.
- It accepts results for that run only, from that user, before the run expires, for the rules it expects.
- Each runner's OSGi component validates the shape of the results it reports. This also gives browser
  runners an OSGi presence, like the other runners.
- Each result records whether it came from the server or the browser, and who ran it.

A headless browser on the server would make browser results authoritative. It is not an option.

## The original

The browser posts the whole audit as JSON (`saveAudit`, at most 1,000,000 characters). The server keeps the
known tab keys (`a11y seo vitals readability ecodesign links jahia`), computes the counts itself and stores
the JSON. It checks the caller's access, but no run binds the results to a request it issued.

## Why

Constraint 2 of the brief. The token and the validation cover the real threat model at little cost.
