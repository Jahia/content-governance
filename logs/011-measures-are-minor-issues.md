# 011 — Measures are issues, minor by default, not a separate kind

**Status:** accepted (2026-12-04), revised (2026-12-09)

## Decision

A measure becomes an issue: a page over 1 MB, a Flesch–Kincaid score below a limit. Its check is minor by
default, and a contributor can change that, as for any check ([018](018-a-rule-has-checks.md)). There is no
separate kind of rule for facts or scores.

## The original

Measure rules always pass and carry values (`readability.statistics`, `seo.tags`, `ecodesign.webVitals`).
A rule's `view` (card, fact, score) and `valueLabels` decide how the v1 panel shows them. The layout also
holds `view.*` entries, which are displays rather than rules.

## Why

One issue model for everything keeps the inspectors, the store and the panel simple.
