# 011 — Measures are low-level issues, not a separate kind

**Status:** accepted (2026-12-04)

## Decision

A measure becomes a nice-to-have issue: a page over 1 MB, a Flesch–Kincaid score below a limit. There is
no separate kind of rule for facts or scores.

## The original

Measure rules always pass and carry values (`readability.statistics`, `seo.tags`, `ecodesign.webVitals`).
A rule's `view` (card, fact, score) and `valueLabels` decide how the drawer shows them. The layout also
holds `view.*` entries, which are displays rather than rules.

## Why

One result model for everything keeps the runners, the store and the UI simple.
