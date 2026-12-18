# 069 — The first v2 release is a prototype, and its data model must last

**Status:** accepted (2026-12-16); merges 001 (2026-12-16)

## Decision

- **The first v2 release is not feature complete.** It ships the groups of checks of
  [063](063-jahia-ships-one-rule-per-rule-type.md) and leaves features for later releases, such as the node audit
  of Content Editor ([008](008-content-editor-audits-draft-values.md)) and the extensions of other modules.
- **Its data model must be right.** The node types and the tree of the groups of checks, the tables of the issue
  store and the GraphQL API are the parts that customers' content, data and code come to depend on. A choice
  that shapes them is settled before the first v2 release; a feature that only adds to them can wait.
- **The work comes in four parts.** Each part settles one area before the next starts:
  1. The inspector SPI and the issues: contract, batching, storage, trust in foreign issues.
  2. The UI.
  3. The AI integration, through extension points: classifier groups, fixers, the editorial frame.
  4. Targets and locators: tracing an issue back to a node, a property or a DOM element.

  Part 4 comes before part 3 ([048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)): a fixer needs to
  know which content it fixes, and a foreign issue only pointed to its main resource.

## The original

v1 grew by merging three modules (GEO Readiness, Page Quality Audit, Content Compliance Scan) and the
editorial-frame prototype, then adding features. It ships about 190 rules, three domains, GEO site audits,
BotRank citations, a `robots.txt` editor, four dashboards and a publish-menu action. Its architecture came from
that growth, not from a plan.

The first plan of v2 (2026-12-04) was a small prototype in four parts, with one rule for each axis it had to
prove, before the product. The logs since [063](063-jahia-ships-one-rule-per-rule-type.md) speak of "the first v2
release".

## Why

The developer: "The first v2 release is a prototype, in the sense that it is not feature complete. What matters
the most is that the data model is right because it's the hardest thing to evolve after customers start using
the module." A screen or a check changes with a release; content stored in node types, rows in the store and
queries written against the API change only with a migration.
