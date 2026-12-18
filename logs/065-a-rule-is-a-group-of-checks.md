# 065 — A rule is a group of checks, and one inspector serves several group types

**Status:** accepted (2026-12-15); revises [019](019-a-rule-type-is-a-node-type-and-an-inspector.md) and the
[glossary](glossary.md); implemented (2026-12-16)

## Decision

- **One inspector serves several group types.** The axe inspector serves the five group types of
  [063](063-jahia-ships-one-rule-per-rule-type.md): WCAG A, WCAG AA and three of best practices. An
  inspector declares the node types it serves, and each node type declares in the CND which checks of
  its inspector it holds. A check id is unique within an inspector, across its node types. A group knows its
  own node type, since its inspector no longer names it.
- **"Rule" becomes "group of checks".** A group of checks, "groupe de vérifications" in French, is the
  JCR node that holds checks. The word rule leaves the interface, the code, the GraphQL API and the
  database:
  - the base node type is `contentgovernance:checkGroup`, and the code says `CheckGroup`;
  - a group type is a node type with no suffix, such as `contentgovernance:wcagA` or
    `contentgovernance:readability`;
  - the columns of the issue store say `group_uuid` and `failed_groups`.
- **The earlier logs keep their words.** A log up to 064 says rule and rule type; read them as group of
  checks and group type. The logs that a merge rewrote on 2026-12-16 use the new words.

## The original

A rule type was a node type and an inspector that agreed on names, one each
([019](019-a-rule-type-is-a-node-type-and-an-inspector.md)), and the axe rule held its 96 checks in one form.

## Why

A form of 96 checks is hard to edit, and its checks belong to several domains. The developer chose the
editing experience: "We feel the edition experience is the thing to favor, at the expense of a small and
weird DX wart." Once a group type no longer maps to one inspector, the word rule names nothing precise:
"we can drop the name rules in favor of something more consistent and easier to understand". The module
is not released, so the names change everywhere at once, and a Jahia that ran the former schema is reset.
