# 008 — Content Editor audits draft values through a server query

**Status:** accepted (2026-12-04), revised (2026-12-09)

## Decision

Content Editor sends the draft values of the form to a GraphQL query with no side effect, and a node audit
runs the server rules of main resources ([017](017-the-inspector-decides-the-scope.md)) on the server. Server
inspectors are side-effect free, so they run on content that is not saved yet, and the node audit stores
nothing. An inspector reads a draft as it reads a saved node: the saved node,
with the draft values on top. Each inspector has one implementation. AI rules there run on demand or
debounced, because each call costs money.

## The original

The compliance part of v1 checks saved content when its section opens. The v1 panel works on a page, and has
no audit of a form in Content Editor.

## Why

One implementation per inspector, and one regex dialect: Java and JavaScript regexes differ, so the same
rule run in both places could create different issues.
