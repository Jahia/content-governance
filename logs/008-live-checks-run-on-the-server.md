# 008 — Content Editor checks unsaved values through a server query

**Status:** accepted (2026-12-04)

## Decision

Content Editor sends the draft values of the form to a GraphQL query with no side effect, and the content
rules run on the server. Content rules are side-effect free, so they run on content that is not saved yet.
Each runner has one implementation. AI rules there run on demand or debounced, because each call costs
money.

## The original

The compliance part of v1 checks saved content when its section opens. The drawer works on a page, and has
no live check of a form in Content Editor.

## Why

One implementation per runner, and one regex dialect: Java and JavaScript regexes differ, so the same rule
run in both places could give two results.
