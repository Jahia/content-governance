# 058 — A system rule names the sites it skips

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[066](066-groups-of-checks-live-in-a-tree-of-module-types.md) and
[040](040-the-form-of-a-rule-reads-rule-settings-checks.md)

## Decision

- **A system rule applies to every site, except the sites it excludes.** The property `sites`, which named the
  sites where a rule applies, gives way to `excludedSites`, a choice list of the sites where it does not. Empty,
  the rule applies to every site, as an empty `sites` did.
- **A site rule** still applies to its own site only, and ignores the field
  ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)).
- The CND, the form of a rule and the resource bundles say so: the label of the field, its tooltip, and the
  description of its fieldset.
- **Outdated audits.** A change of `excludedSites` concerns the sites that it no longer excludes, whose audits
  miss the issues of the rule. A site that it newly excludes no longer reads the stored issues of the rule.
- The module is not released: the property is replaced, with no migration. The development Jahia starts
  fresh.

## Implemented (2026-12-11)

- **The property.** `contentgovernance:rule` declares `excludedSites` in `definitions.cnd`, a choice list of the
  sites through the `nodes` initializer of Jahia, as `sites` was, and `sites` is gone. The form
  `contentgovernance_rule.json` puts it in the fieldset "Where the rule applies". `RuleTypesTest` and
  `dev/rule-forms.mjs` reserve the name `excludedSites`, and the loader never reads it as a setting.
- **The loader.** `RuleLoader.appliesTo(owner, excludedSites, siteKey)` states the rule: a system rule applies
  to a site that its `excludedSites` does not name, and a site rule to its own site only. `rulesFor` keeps the
  rules that apply, as before. The record `Rule` no longer holds the sites: no reader used them after the
  loader.
- **Outdated audits.** No other code changes. The last change of the rules of a site is the latest
  `jcr:lastModified` of the rules that `rulesFor` returns, and a reader rates only the issues of these rules
  ([022](022-the-api-rates-what-the-core-stored.md)). A change of `excludedSites` dates the rule, so a site
  that it no longer excludes reads an outdated audit, and a site that it newly excludes no longer gets the
  rule nor its stored issues. `RuleLoaderTest` tests the rule, `GqlStateTest` the outdated audit and
  `RatedIssueTest` the hidden issues.
- **The texts**, in English and in French: the label "Excluded sites", "Sites exclus"; the tooltip, which says
  that an empty field covers every site, a new site included, and that a site rule ignores it; the
  description of the fieldset; and the empty state of the site view when no rule applies (`noRules`).
- **The scripts.** The temporary rule of `dev/store-contract.groovy` excludes every site, where it named the
  fake site `cg2-contract`. `dev/seed-rules.sh` writes no `excludedSites`: the 16 system rules apply to every
  site.
- **No migration.** The development Jahia was reset before the new definitions deployed.

Verified on 2026-12-11 on the fresh development Jahia:

- The type `contentgovernance:rule` declares `excludedSites`, multiple, and no `sites`. Content Editor shows
  "Excluded sites" and its tooltip under "Where the rule applies", and offers Digitall, Demo Site Luxe and
  System Site. The French form reads "Sites exclus".
- `rules(siteKey)` returns 17 rules for Digitall and 16 for Luxe. An audit from the panel stored 82 issues on
  Digitall home and 32 on Luxe home.
- The rule "Titles have 30 to 60 characters, meta descriptions 50 to 160" holds 2 issues on each home.
  Luxe excluded: `rules(siteKey: "luxe")` no longer returns it, Luxe home reads 30 issues, none of the rule,
  and stays relevant, and the domain SEO & GEO of Luxe counts 0 major issues instead of 2. Digitall home still
  reads the 2 issues of the rule.
- The field emptied again: Luxe gets the rule back, with its 2 stored issues, and its audit is outdated. The
  panel shows Outdated and 18 major issues. The rule is back as seeded, with no `excludedSites`, and both
  homes, audited again, are relevant.
- The contract of the store passes its 50 checks, the removal of a domain folder of rules among them.

Open:

- A change of `excludedSites` outdates the audits of every site that the rule applies to after the change, not
  only of the sites that it no longer excludes: Digitall home read outdated when Luxe was excluded. A rule has
  one date of change, as with `sites`, and
  [016](016-issues-are-relevant-until-their-inputs-change.md) leaves open which pages a change of a rule
  outdates.

## The original

A v1 rule names, in its `sites` property, the sites where it is on by default, or `*` for every site, its
default value.

## Why

A rule that names its sites leaves out every site created after it, and naming one site drops all the others.
A rule that names the sites it skips covers a new site from its creation: excluding a site is the exception.
Customers prefer it this way: they want a rule on all their sites, which are many, except a few.
