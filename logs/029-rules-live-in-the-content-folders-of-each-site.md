# 029 — Rules live in the content folders of the system site and of each site

**Status:** accepted (2026-12-10); revises [004](004-rules-live-in-the-system-site.md), verified on Jahia 8.2.2.9
with jContent 3.8.2; domains revised by [043](043-domains-are-tabs-and-sections.md); a site where the module
is off revised by [054](054-a-site-where-the-module-is-disabled-shows-none-of-its-entries.md); `sites` revised by
[058](058-a-system-rule-names-the-sites-it-skips.md): a system rule names the sites it excludes

## Decision

The rules that apply to a site are the rules in its own content folders and the rules in the content folders
of the system site that apply to it:

- A rule is a node of a rule type anywhere under `/sites/<site>/contents`, in any folder and at any depth.
  The folder `contents/content-governance` of the system site, where `dev/seed-rules.sh` seeds the Jahia
  rules, is one such folder and has no special role.
- A **system rule**, in the content folders of the system site, applies to the sites that its `sites`
  property names, or to every site when the property is empty. Since [058](058-a-system-rule-names-the-sites-it-skips.md), it
  applies to every site except the sites that its `excludedSites` property names.
- A **site rule**, in the content folders of a site, applies to that site only. It ignores its `sites`
  property: the loader gives it the key of its site in place of the property. The form says so in the
  tooltip of the field, because jContent cannot hide a field on one site and show it on another. Since
  [058](058-a-system-rule-names-the-sites-it-skips.md), it ignores `excludedSites`, and the loader keeps it for its own site only.
- The two sets add up. A site rule does not replace or hide a system rule, even when both have the same
  type and checks: each creates its own issues, as two system rules do
  ([018](018-a-rule-has-checks.md)).
- A rule outside the content folders, such as a rule dropped in an area of a page, does not load.

`RuleLoader.rulesFor(siteKey)` runs one JCR query per site: the system site, then the site. The GraphQL query
`rules(siteKey)`, every audit and the panel read the rules through it, so they need no change.

**Removal.** The removal listener purges the issues of a rule removed from the content folders of any site,
and no longer only under `contents/content-governance` of the system site. A content folder holds main
resources too, such as news items, and a removal event gives no node type, so the listener purges an id
removed from a content folder both as a rule and as a main resource. Ids are unique, so the wrong half
deletes nothing.

**Contributing a rule in jContent.** The rule types show in the menu "New content" of a content folder:

- They are grouped under "Content governance rules", the label of the mixin `contentgovernancemix:rules`.
  `contentgovernance:rule` extends it in place of `jmix:droppableContent`, which the mixin extends: a content
  folder accepts only `jmix:droppableContent`. Before, they showed under "base", by their system names.
- jContent offers a type, and Content Editor applies the form overrides of a module, only on a site where
  the module is on. The module now sets `Jahia-Deploy-On-Site: system`, so Jahia turns it on in the system
  site when it installs the module. A site that wants its own rules turns the module on, as for any
  module. A site where it is off still gets the system rules that apply to it. Since
  [054](054-a-site-where-the-module-is-disabled-shows-none-of-its-entries.md), only through the API: jContent
  shows none of the entries of the module on that site, and turning the module off deletes the site rules.
- The field `sites` is a choice list of the sites that the contributor can read, through the `nodes`
  initializer of Jahia (`/sites;jnt:virtualsite;name`), which stores the key of each site. A contributor
  no longer types a site key. Since [058](058-a-system-rule-names-the-sites-it-skips.md), the field is `excludedSites`.

**Domains** ([005](005-the-tree-is-the-layout.md)). The domain of a rule is the path of its folder from the
`contents` folder of its site, such as `content-governance/seo`. A site rule and a system rule whose folders
have the same path are in the same domain, so a site that copies the folders of the system site adds its
rules to the domains of Jahia, and a site that creates its own folder creates its own domain. A rule right
under `contents` has no domain. No interface groups by domain yet: this states what a later grouping reads.

**Outdated audits** ([016](016-issues-are-relevant-until-their-inputs-change.md)). A change to a rule makes
outdated the audits of the main resources of the sites the rule applies to, and only those:

- A site rule: its own site.
- A system rule: the sites it names, or every site. A change of `sites` concerns the sites it adds, whose
  audits miss its issues. A site that it removes no longer reads its stored issues, since a reader sees
  only the issues of the rules that apply ([022](022-the-api-rates-what-the-core-stored.md)). Since
  [058](058-a-system-rule-names-the-sites-it-skips.md): every site except the sites it excludes. A change of `excludedSites`
  concerns the sites that it no longer excludes, and a site that it newly excludes no longer reads its
  stored issues.
- A rule moved from one site to another is a removal from the first and an addition to the second.

The date of the last change of the rules of a site is the latest `jcr:lastModified` of the rules that
`rulesFor` returns for it, which the UI reads from the uuids of `rules(siteKey)`
([037](037-the-browser-rates-a-main-resource-as-relevant-or-outdated.md)): a site rule counts there with no
other change.

## Revision

[043](043-domains-are-tabs-and-sections.md) roots the domains at `contents/content-governance` of each site,
in place of `contents`: the domain of a rule is the path of its folder from there, such as `seo`. A rule
elsewhere in the content folders still loads and runs, and it shows under "Other rules". The label of a
domain is the `jcr:title` of its folder, of the system site first, then of the site
([044](044-rules-and-domains-take-their-title-from-jcr-title.md)).

## The original

v1 seeds its rules into `/sites/systemsite/contents/content-governance/<domain>/<subdomain>/`, and a site adds
rules anywhere under its own `contents`. A rule outside the tree of the system site names its subdomain in a
property, and a site rule cannot reuse the id of a system rule ([004](004-rules-live-in-the-system-site.md)).
The v1 types extend `ccsmix:complianceContent`, a mixin over `jmix:droppableContent`, which groups them in
the menu of jContent.

The first version of v2 read the rules under `/sites/systemsite/contents/content-governance` only. A
contributor who created a rule in jContent met these causes, reproduced on 2026-12-10:

1. In the system site, "New content" offered no rule type: the module was not on in the system site.
2. In Digitall, where the module is on, the rule types showed under "base" with their system names, such as
   `regexpRule`, and the form showed the raw property names in the order of the CND.
3. The rule saved in Digitall, and `rules(siteKey: "digitall")` did not return it: the loader read the system
   site only, so no audit ran it and the panel never showed its issues.
4. The removal listener tied the rules to the same path, so a removed site rule would have kept its issues.

## Why

Constraint 6 of the brief puts the rules in the content folders of the system site, and constraint 9 gives
them the sites they apply to. A site team that owns its rules is the case that 004 left for later, and v1
already supports it. Reading every content folder needs no new location to learn: a contributor creates a
rule where jContent lets them, and it runs. A site rule that names other sites would let a site team write
rules for sites it does not own, so the site of a rule wins over its `sites` property. Since
[058](058-a-system-rule-names-the-sites-it-skips.md), over its `excludedSites` property.

Domains by relative path keep the tree the only statement of placement (005) and need no property. A site
rule that names its domain in a property, as in v1, would bring back a second source of placement.

Open:

- A site cannot opt out of a system rule that applies to every site, other than by an administrator of the
  system site naming the other sites. Since [058](058-a-system-rule-names-the-sites-it-skips.md), the administrator excludes
  the site instead.
- jContent lets a contributor drop a rule in an area of a page, since a rule type must be
  `jmix:droppableContent` to live in a content folder. Such a rule does not load and shows no error.
- The label of a domain in an interface: the title of the folder of the site, or of the system site.
- A rule moved to another site keeps its issues on the first site in the store, hidden, until the main
  resources are audited again or removed.
