# 001 — Build a prototype in four parts before the product

**Status:** accepted (2026-12-04); revised (2026-12-11): part 4 comes before part 3

## Decision

We first build a small prototype that confirms the architecture, with only a few rules, a basic back end
and a basic UI. Each part settles one area before the next starts:

1. The inspector SPI and the issues (contract, batching, storage, trust in foreign issues).
2. The UI.
3. The AI integration (classifier rules, fixers, editorial frame), through extension points.
4. Targets and locators: tracing an issue back to a node, a property or a DOM element.

The prototype ships one rule for each axis it must prove:

| Rule                                             | Scope         | Inspector         | Proves                                                         |
| ------------------------------------------------ | ------------- | ----------------- | -------------------------------------------------------------- |
| A forbidden term, as a regexp on a text property | main resource | server            | A rule a contributor creates; the node audit in Content Editor |
| Meta description length                          | main resource | server            | Several rules of one inspector, batched                        |
| Image alt text (axe-core)                        | main resource | foreign (browser) | The foreign audit token; the validation by its inspector       |
| Page weight over 1 MB                            | main resource | foreign (browser) | A measure as a minor issue                                     |
| A valid sitemap                                  | site          | server            | The site scope                                                 |
| An AI classifier rule (part 3)                   | main resource | ai-assistant      | A decoupled inspector, with its fixer                          |

Part 1 stores issues with a minimal target, `{nodeUuid, property?, language?}` plus an open map, and part 4
reshapes it.

The product (the full rule catalog, dashboards, GEO readiness and the rest) comes after.

## The original

v1 grew by merging three modules (GEO Readiness, Page Quality Audit, Content Compliance Scan) and the
editorial-frame prototype, then adding features. It ships about 190 rules, three domains, GEO site audits,
BotRank citations, a `robots.txt` editor, four dashboards and a publish-menu action. Its architecture
came from that growth, not from a plan.

## Why

The constraints are now known. A small prototype tests the decisions that are expensive to change (rule
model, inspector contract, issue model, locators) before the catalog depends on them.

## Revision (2026-12-11): part 4 before part 3

The targets and the locators come before the AI integration ([048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)).
A fixer needs to know which content it fixes, and a foreign issue only pointed to its main resource.
