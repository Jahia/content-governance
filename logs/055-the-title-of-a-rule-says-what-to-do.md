# 055 — The labels of the checks and the messages say what to do, and a group has no advice

**Status:** accepted (2026-12-11), implemented (2026-12-11); the reserved name `sites` revised by
[058](058-a-system-rule-names-the-sites-it-skips.md): `excludedSites`; revised (2026-12-16): the title of a group
is a name, as the patch of [066](066-groups-of-checks-live-in-a-tree-of-module-types.md) seeds it, and what to do
is said by the labels of the checks and the messages of the issues

## Decision

- **The title of a group is a name**, `jcr:title`
  ([044](044-rules-and-domains-take-their-title-from-jcr-title.md)), such as "Readability" or "WCAG A", as the
  patch of [066](066-groups-of-checks-live-in-a-tree-of-module-types.md) seeds it. It says which group a
  contributor reads, in the panel and in jContent.
- **What to do is said by the check and the issue.** The label of a check names the problem or the expected
  practice, such as the help text of an axe-core rule, "Images must have alternative text"
  ([040](040-the-form-of-a-rule-reads-rule-settings-checks.md)). The message of an issue says what is wrong and
  where: "Forbidden term "leading"", "A sentence has 32 words, more than 25".
- **The `advice` property is gone**: from the CND, the form of a group, the GraphQL API, the panel and the site
  page.

## Implemented (2026-12-11)

- **The property.** `advice` is gone from `definitions.cnd`, from the form of a group and from the two bundles. The
  API has no `advice` (`GqlCheckGroup`, `Domains`, `schema.graphql`). The browser reads none: the page Site audit
  shows no line under a group, and an open check of By check shows the title of its group only when it differs
  from the label of the check.
- **No node holds `advice`.** The development Jahia was reset before the new definitions deployed: a JCR-SQL2 query
  for a group with `advice` returns none.

Open:

- The description of the title in the form still asks for what the contributor does or keeps to, such as "Links
  say where they go", rather than a name: it should ask for a name.

## The original

A v1 rule holds `label`, `advice` and `title` as translatable properties. The advice shows under the rule.

From 2026-12-11 to the patch of [066](066-groups-of-checks-live-in-a-tree-of-module-types.md), the title of a rule
said what to do, such as "Every visitor can read and use the page", and a rule that mixed two concerns, such as the
forbidden terms of Digitall, became two rules.

## Why

- The message of an issue already says what is wrong and where.
- The advice is one text for every issue of its group, so it often does not fit them. The forbidden terms of
  Digitall advised "Replace a vague call to action with words that say where the link goes" on "leading". The
  advice of the accessibility rule, "Fix what axe-core reports, starting with the major issues", said nothing
  that the issues do not.
- It costs a field in the form, a text in each language, and a line under each group in the panel.
- One group of each type ships ([063](063-jahia-ships-one-rule-per-rule-type.md)), and its title names the type, so
  a contributor finds the group that the documentation and the release notes name.
