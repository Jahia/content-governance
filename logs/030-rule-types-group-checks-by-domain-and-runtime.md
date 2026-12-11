# 030 — Rule types group the checks of v1 by domain and by runtime

**Status:** accepted (2026-12-10); verified on Jahia 8.2.2 with the Digitall About page; revised by
[055](055-the-title-of-a-rule-says-what-to-do.md): no advice, the forbidden terms are two rules; revised by
[058](058-a-system-rule-names-the-sites-it-skips.md): `excludedSites` replaces `sites`

## Decision

The v1 rules that port become the checks of 15 rule types. A rule type holds the checks of one domain that
run in one place, on the server or in the browser, because an inspector is one or the other
([019](019-a-rule-type-is-a-node-type-and-an-inspector.md)) and a rule lives in the folder of one domain.

| Domain            | Server rule types                                                    | Foreign rule types        |
| ----------------- | -------------------------------------------------------------------- | ------------------------- |
| Editorial, health | `regexpRule` (forbidden terms, placeholder text), `translationsRule` | `templateLabelsRule`      |
| SEO               | `seoMetadataRule`, `sitemapRule`                                     | `seoTagsRule`             |
| Accessibility     | `richTextRule`                                                       | `axeRule`, `pageHtmlRule` |
| Readability       | `readabilityRule`                                                    |                           |
| Links             | `linksRule`                                                          |                           |
| Ecodesign         |                                                                      | `ecodesignRule`           |
| GEO               | `geoSiteRule` (site scope)                                           | `geoPageRule`             |

- `seoMetadataRule` replaces `metaDescriptionLengthRule`: it checks the length of the title and of the
  meta description of a main resource.
- `ecodesignRule` replaces `pageWeightRule`: the check `tooHeavy` is now `pageWeight`.
- `axeRule` declares the 96 axe-core rules of the list, 49 enabled and 47 `disabled`. The axe rule `label`
  is the check `fieldLabel`, because `label` is a property of every rule
  ([019](019-a-rule-type-is-a-node-type-and-an-inspector.md)). `RuleTypesTest` refuses a check named
  `sites`, `label` or `advice`. Since [055](055-the-title-of-a-rule-says-what-to-do.md), `sites` only. Since
  [058](058-a-system-rule-names-the-sites-it-skips.md), `excludedSites` only.
- The heading outline check of GEO is the check `headingOutline` of `readabilityRule`: it reads the same
  texts.
- The default of each check property is the severity that v1 ships. Each setting has the default of the v1
  documentation.
- `dev/seed-rules.sh` creates one rule of each type in the system site, with an English and a French label
  and advice, and no check value: the defaults apply. It adds the placeholder text rule, a `regexpRule`.
  Since [055](055-the-title-of-a-rule-says-what-to-do.md), no advice, and the forbidden terms are two `regexpRule`: vague calls to action and
  marketing words.
- `RuleTypesTest` reads `definitions.cnd` and checks that the check properties of each rule type are the
  check ids of its inspector, in the same order. It closes the first open point of 019 for the rule types
  of this module.

## The original

v1 has 155 rules of one node type. Each rule names its runner and its trigger, and a family of rules shares
one runner, such as the 105 axe-core rules or the regexp rules.

## Why

- Few rule types keep the menu "New content" short, and one rule holds the related checks that a
  contributor enables together.
- A rule type per domain and runtime follows the folders that the seed script creates, and an inspector
  never mixes server and browser code.
- Renaming the label check before the first release costs nothing. A later rename hides the stored issues
  of the old id.

## Open

- The rules not yet ported: see the list in the report of the port.
- Deploying a CND that removes a property of an existing node type is a major change, and Jahia refuses the
  module. On a lab, unregistering the node types of the module before the deploy works around it.
