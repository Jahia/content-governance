# 044 — Rules and domains take their title from `jcr:title`

**Status:** accepted (2026-12-10); revises [036](036-a-check-is-labelled-by-the-property-of-its-rule-type.md);
revised by [055](055-the-title-of-a-rule-says-what-to-do.md): a title says what to do, a rule has no advice

## Decision

- **The title of a rule is `jcr:title`.** `contentgovernance:rule` extends `mix:title`, whose `jcr:title` is
  translatable, in place of its own `label` property, which held the same text. jContent shows the title in
  its lists, its tree, its search and its pickers, which read the display name of a node: "Accessible rich
  texts" in place of `rich-text`.
- **The title of a domain is the `jcr:title` of its folder.** `jnt:contentFolder` already extends `mix:title`,
  so a folder needs no new type: "Accessibility" in place of `accessibility`
  ([043](043-domains-are-tabs-and-sections.md)).
- The UI reads the title of a rule in the interface language, then in English, then its node name as words,
  as it read `label` ([036](036-a-check-is-labelled-by-the-property-of-its-rule-type.md)). The GraphQL API
  returns the title of each level of a domain with the same fallback.
- The form of every rule shows the field `jcr:title` first, labelled "Title", with its own tooltip through
  the `labelKey` and `descriptionKey` of the form: the declaring type of `jcr:title` is `mix:title`, so its
  label comes from Jahia otherwise.
- `dev/seed-rules.sh` gives every domain folder and every rule an English and a French title. A rule title
  names the rule within its domain, such as "Accessibility of the rendered page" in the domain
  Accessibility. Since [055](055-the-title-of-a-rule-says-what-to-do.md), a title says what to do, such as "Every visitor can read and use the page".
- **The name of a rule type is short**, such as "Rich texts" or "Accessibility (axe)", so that the Type
  column of jContent shows it whole. The "New content" menu groups the rule types under "Content governance
  rules" ([029](029-rules-live-in-the-content-folders-of-each-site.md)), so their names drop the word "rule".
  The description of each type keeps the long text.
- **The French resource bundle is in ASCII.** Jahia reads the resource bundle of a module as ISO-8859-1, and
  showed "MÃ©tadonnÃ©es SEO" for the UTF-8 file. Every character beyond ASCII is a `\uXXXX` escape, and
  `dev/rule-forms.mjs` writes the bundles that way.

Removing `label` is a major change of the definitions, which Jahia refuses on a running server: the lab
unregistered the node types of the module before the deployment, and its rules were seeded again.
No upgrade moves `label` to `jcr:title`: v2 was never released, so no rule from before this log exists.

Declined:

- **Keeping `label` next to `jcr:title`.** Two titles for one rule would differ, and jContent reads only
  `jcr:title`.

Open:

- `advice` could become `jcr:description`, which `jnt:content` has through `jmix:description`. It was not
  checked how jContent shows that property. Settled by [055](055-the-title-of-a-rule-says-what-to-do.md): a rule has no advice.

## The original

A v1 rule holds `label`, `advice` and `title` as translatable properties, and its folders have system names
only. jContent shows the system names of the folders and of the rules.

## Why

The developer read raw system names in jContent: `accessibility`, `rich-text`, and a Type column cut to
"Rich text accessibility …". `jcr:title` is where Jahia looks for the title of any node, so one property
serves jContent, the panel and the site view, in every language (constraint 15 of `prompt.md`).
