# 001 — Build a prototype in four parts before the product

**Status:** accepted (2026-12-04)

## Decision

We first build a small prototype that confirms the architecture, with only a few rules, a basic back end
and a basic UI. Each part settles one area before the next starts:

1. The runner SPI and the results (contract, batching, storage, trust in browser results).
2. The UI.
3. The AI integration (classifier rules, fixers, editorial frame), through extension points.
4. Targets and locators: tracing a finding back to a node, a property or a DOM element.

The prototype ships one rule for each axis it must prove:

| Rule | Level | Runs on | Proves |
|---|---|---|---|
| A forbidden term, as a regexp on a text property | content | server | A rule a contributor creates; the live check in Content Editor |
| Meta description length | page | server | Several rules of one runner, batched |
| Image alt text (axe-core) | page | browser | The run token; the validation of the runner's OSGi component |
| Page weight over 1 MB | page | browser | A measure as a suggestion |
| A valid sitemap | site | server | The site level |
| An AI classifier rule (part 3) | content or page | ai-assistant | A decoupled runner and a fixer |

Part 1 stores findings with a minimal target, `{nodeId, property?, language?}` plus an open map, and part 4
reshapes it.

The product (the full rule catalog, dashboards, GEO readiness and the rest) comes after.

## The original

v1 grew by merging three modules (GEO Readiness, Page Quality Audit, Content Compliance Scan) and the
editorial-frame prototype, then adding features. It ships about 190 rules, three domains, GEO scans,
BotRank citations, a `robots.txt` editor, four dashboards and a publish-menu action. Its architecture
came from that growth, not from a plan.

## Why

The constraints are now known. A small prototype tests the decisions that are expensive to change (rule
model, runner contract, result model, locators) before the catalog depends on them.
