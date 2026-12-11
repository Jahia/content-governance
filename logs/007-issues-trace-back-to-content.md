# 007 — Issues trace back to a node, a property or a DOM element

**Status:** direction accepted (2026-12-04); part 4 of the prototype refines it; tier 2 settled by
[048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)

## Decision

An issue carries a normalized target, so that the panel groups the issues of one piece of content across
rules and inspectors. Proposed shapes: `{nodeUuid, property?, language?, range?}`, `{selector}` and `{url}`.

Tracing an issue back to content works in three tiers:

1. A rule that reads a value targets the property itself. A rule on the meta description is a server rule of main resources:
   it inspects the property, not the rendered HTML ([017](017-the-inspector-decides-the-scope.md)).
2. A foreign rule finds an element in the rendered HTML, and the element resolves to its nearest content
   node through the markers of the edit-mode render. (To verify on jContent 3.8: the wrapper with
   `jahiatype="module"` and the path of the node.)
3. A unique match of the text of the issue against the properties of that node narrows it to a field.

The goal is a model that is extensible, powerful and actionable. It will take several iterations.

## The original

A `Finding` holds a `locator` (a CSS selector of the server render or of the preview), an optional
`contentId` and `property`, and `start`/`end` offsets in values for term rules. Each v1 check fills what
it knows. The v1 panel, a drawer, highlights by selector, and offers Edit only when the v1 check named the
property.

## Why

Constraints 5, 10 and 12 of the brief: issues are actionable, and the panel groups issues by content (for
example a regexp rule and an AI rule on the meta description, side by side). That grouping needs one key
per target, whatever the inspector.
