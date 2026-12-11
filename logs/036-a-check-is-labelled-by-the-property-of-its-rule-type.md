# 036 — A check is labelled by the property of its rule type

**Status:** accepted (2026-12-10), revised on 2026-12-10; revised by [055](055-the-title-of-a-rule-says-what-to-do.md): a rule has no advice

## Decision

- The label of a check is the label of the property of its rule type, in the interface language: the
  check `tooShort` of `contentgovernance:metaDescriptionLengthRule` shows the label of the property
  `tooShort` of that node type ([019](019-a-rule-type-is-a-node-type-and-an-inspector.md)). Content Editor
  shows the same label in the form of the rule, so a contributor reads one name for a check in the form and
  in the issues.
- The UI reads the labels of every rule type in one query of the GraphQL API of Jahia:
  `jcr.nodeTypes(filter: {includeTypes: ["contentgovernance:rule"]})`, with the `displayName` of each
  property. A rule type that another module adds shows its labels with no change to content governance
  (constraint 8).
- The labels come from the resource bundle of the module that declares the rule type, with the keys of
  Jahia: `contentgovernance_metaDescriptionLengthRule.tooShort`. Jahia returns the name of the property
  when no bundle labels it, so the UI then shows the id as words: `tooShort` reads "Too short", `imageAlt`
  reads "Image alt". A check with no label yet still reads well, in English.
- The label of a rule is its `label` property, in the interface language, then in English, then its node
  name as words. The **advice** of the rule, its `advice` property read the same way, shows under the rule
  in the grouping by rule. Since [055](055-the-title-of-a-rule-says-what-to-do.md), a rule has no advice.
- The label of a content is its `displayName` in the content language, and the label of a field is the
  label of the property definition, read from the content in the interface language. A property that the
  content does not hold, such as an empty `jcr:description`, shows its name as words.
- The rule type has a label too, the label of its node type, which shows when a rule has no label.

Declined:

- **A label in the bundle of the inspector**, next to its messages ([015](015-every-text-is-translated.md)).
  It needs a new method in the core API, and it gives a check a second name, different from the one in the
  form of the rule.
- **Labels of the checks in the locales of the UI.** They would list the checks of one module, and miss
  the checks of a rule type that another module adds.

Open:

- The resource bundle of the rule types does not exist yet: every check shows its id as words until it
  ships, with an English and a French label for each check.
- An axe check keeps the camelCase id of its property, such as `colorContrast`; its label should name the
  problem, as the axe-core help does.

## Revision

The label of a rule is now its `jcr:title`, with the same fallback, and the `label` property is gone
([044](044-rules-and-domains-take-their-title-from-jcr-title.md)).

## The original

A v1 rule holds its own `label`, `advice` and `title` as internationalized properties. A check of v1 is a
rule, so the label of the rule is the label of the check.

## Why

The first UI showed the id of each check, such as `tooShort`, which a contributor cannot read
([027](027-the-first-ui-lists-the-issues-of-a-site.md)). A check is a property of its rule type, so Jahia
already knows where its label lives and how to translate it.
