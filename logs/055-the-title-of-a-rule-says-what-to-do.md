# 055 — The title of a rule says what to do, and a rule has no advice

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[003](003-the-rule-type-selects-its-inspector.md), [015](015-every-text-is-translated.md),
[019](019-a-rule-type-is-a-node-type-and-an-inspector.md), [030](030-rule-types-group-checks-by-domain-and-runtime.md),
[036](036-a-check-is-labelled-by-the-property-of-its-rule-type.md),
[040](040-the-form-of-a-rule-reads-rule-settings-checks.md),
[044](044-rules-and-domains-take-their-title-from-jcr-title.md) and
[045](045-the-api-rates-and-the-browser-presents.md); the reserved name `sites` revised by
[058](058-a-system-rule-names-the-sites-it-skips.md): `excludedSites`

## Decision

- **A rule has one text: its title**, `jcr:title` ([044](044-rules-and-domains-take-their-title-from-jcr-title.md)).
  It says what the contributor does or keeps to, such as "Links say where they go" or "Write Jahia, never
  Jahia CMS", rather than naming the rule, such as "Forbidden terms".
- **The `advice` property is gone**: from the CND, the form of a rule, the GraphQL API
  (`ContentGovernanceRule.advice`), the panel and the site page. The description of the title in the form says
  how to write it, with an example.
- The rules that `dev/seed-rules.sh` adds take titles of that form. A rule that mixes two concerns, such as the
  forbidden terms of Digitall, which catch vague calls to action and marketing words, becomes two rules.

## Implemented (2026-12-11)

- **The property.** `advice` is gone from `contentgovernance:rule` in `definitions.cnd`, from the form
  `contentgovernance_rule.json` and from the two bundles. The API has no `ContentGovernanceRule.advice`
  (`GqlRule`, `Domains.RuleTexts`, `schema.graphql`). The browser reads none (`RuleFields`, `Rule`,
  `RuleLabel`): the page Site audit shows no line under a rule (`RuleGroups`), and an open check of By check
  shows the title of its rule only when it differs from the label of the check (`RuleLine`). `RuleTypesTest`
  and `dev/rule-forms.mjs` reserve the name `sites` only. Since [058](058-a-system-rule-names-the-sites-it-skips.md),
  `excludedSites` only.
- **The form.** The description of the title reads: What the contributor does or keeps to, such as "Links say
  where they go" or "Write Jahia, never Jahia CMS", rather than a name, such as "Forbidden terms". The French
  says the same. The description of the fieldset "What contributors read" names the title only.
- **The seeded rules.** `dev/seed-rules.sh` writes a title only, in English and in French: 16 rules in the
  system site, such as "Every visitor can read and use the page" or "Titles have 30 to 60 characters, meta
  descriptions 50 to 160", and "Digitall: a title says more than About" in Digitall. The forbidden terms of
  Digitall are two `regexpRule`: `vague-calls-to-action`, "Links say where they go, never click here or read
  more" (click here, read more, learn more), and `marketing-words`, "Say what the product does, not that it
  is leading or innovative" (leading, innovative).
- **No node holds `advice`.** The development Jahia was reset before the new definitions deployed, and the
  seed writes none: a JCR-SQL2 query for a rule with `advice` returns none. Another Jahia whose rules hold
  `advice` needs the values removed, or a reset, before it deploys this version.

Verified on 2026-12-11 on the fresh development Jahia: the introspection of `ContentGovernanceRule` lists no
`advice`, the 19 types of the module in `schema.graphql` match the server, and an audit of Digitall home from
the panel stored 82 issues under 9 of the new titles, 4 of them under "Say what the product does, not that it
is leading or innovative".

## The original

A v1 rule holds `label`, `advice` and `title` as translatable properties. The advice shows under the rule.

## Why

- The message of an issue already says what is wrong and where: "Forbidden term "leading"", "A sentence has 32
  words, more than 25".
- The advice is one text for every issue of its rule, so it often does not fit them. The forbidden terms of
  Digitall advise "Replace a vague call to action with words that say where the link goes" on "leading". The
  advice of the accessibility rule, "Fix what axe-core reports, starting with the major issues", says nothing
  that the issues do not.
- It costs a field in the form, a text in each language, and a line under each rule in the panel. A title
  written as what to do carries what only an administrator knows, such as a convention of the house.
- The open point of 044, whether `advice` becomes `jcr:description`, no longer arises.
