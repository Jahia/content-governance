# 007 — Findings trace back to a node, a property or a DOM element

**Status:** direction accepted (2026-12-04); part 4 of the prototype refines it

## Decision

A finding carries a normalized target, so that the UI groups the issues of one piece of content
across rules and runners. Proposed shapes: `{nodeId, property?, language?, range?}`, `{selector}` and
`{url}`.

Tracing a finding back to content works in three tiers:

1. A rule that checks a value targets the property itself. A rule on the meta description runs on the
   property, not on the rendered HTML.
2. A page rule finds an element in the rendered HTML, and the element resolves to its nearest content
   node through the markers of the edit-mode render. (To verify on jContent 3.8: the wrapper with
   `jahiatype="module"` and the path of the node.)
3. A unique match of the text of the finding against the properties of that node narrows it to a field.

The goal is a model that is extensible, powerful and actionable. It will take several iterations.

## The original

A `Finding` holds a `locator` (a CSS selector of the server render or of the preview), an optional
`contentId` and `property`, and `start`/`end` offsets in values for term rules. Each check fills what it
knows. The drawer highlights by selector, and offers Edit only when the check named the property.

## Why

Constraints 5, 10 and 12 of the brief: results are actionable, and the UI groups issues by content (for
example a regexp rule and an AI rule on the meta description, side by side). That grouping needs one key
per target, whatever the runner.
