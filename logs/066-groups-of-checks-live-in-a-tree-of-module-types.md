# 066 — Groups of checks live in a tree of module types, and the module seeds the system site once

**Status:** accepted (2026-12-15); a domain has no sections; implemented (2026-12-16), verified on Jahia 8.2.2.9
with Digitall and Luxe; merges 004, 005, 006, 029 and the tree of 043 (2026-12-16)

## Decision

- **A tree of module types.** `contents/content-governance` is a `contentgovernance:root`, which holds only
  `contentgovernance:pageRoot` and `contentgovernance:siteRoot` nodes, `page-level` and `site-level` (2026-12-17).
  The CND quotes the two names, because the lexer reads an unquoted `-` as the start of a property.
  `page-level` holds only `contentgovernance:domain` nodes, which hold only groups of checks. A group of checks
  is no longer `jmix:droppableContent`, so Page Builder, the Pages accordion of jContent, paste and drag cannot put one in
  a page. The root is droppable, which a site's `contents` requires, and `jmix:hiddenType`, so no creation menu
  offers it. The JCR refuses a group outside a domain, so the module drops its handling of orphan groups.
- **The tree is the layout.** The place of a group is the only statement of where it shows: its domain is the
  domain that holds it. A contributor creates a group in its domain, and can move a group that Jahia ships to
  another domain. The interface reads the tree that contributors edit in jContent, and needs no layout of its own.
- **The cost: no categories.** A category of the type selector must be a droppable mixin, so the list of group
  types in a domain is flat, with its labels, icons and filter.
- **The site level has no domains (2026-12-16).** `contents/content-governance/site-level` is a
  `contentgovernance:siteRoot`, which holds the groups that run on the site directly. Until 2026-12-17 it was a
  second root, `contents/content-governance-site`. A group type is a page group or a site group by its
  supertype: a domain accepts only page groups and `site-level` only site groups, so each creation menu offers
  the right types, and the scope comes from the type, not from a property. The
  site audit is one page with a few checks, so it lists its groups without tabs; the site groups of the system
  site and of the site add up.
- **A site gets no node (2026-12-17).** `src/main/import/repository.xml` holds no content, so enabling the module
  on a site creates nothing in it. Until 2026-12-17 it held both roots, which Jahia copied, empty, into each site
  where the module was enabled.
- **A patch seeds the system site once.** `01-default-groups.started.groovy` creates, in the system site, the
  root and its two nodes when they are absent, the four domains, Writing, SEO & GEO, Accessibility and Performance, and the 11
  groups of [063](063-jahia-ships-one-rule-per-rule-type.md), with English and French titles. Jahia runs it once
  and records it; it does not run again on an upgrade, a restart, a reinstall or after a failure. Contributors
  own the domains and the groups afterwards: an upgrade never changes, moves or brings back one they changed,
  renamed or deleted. A later release that adds a default group or domain adds a patch file. The name has no
  version prefix, which Jahia would compare to its own version.
- **The system site and each site add up.** The groups that apply to a site are the groups of its own roots and
  the groups of the roots of the system site that apply to it. A system group applies to every site except the
  sites it excludes ([058](058-a-system-rule-names-the-sites-it-skips.md)). A site group applies to its own site
  only, and ignores `excludedSites`. A site group does not replace or hide a system group, even when both have
  the same type and checks: each creates its own issues ([018](018-a-rule-has-checks.md)).
- **The module is on in the system site.** The module sets `Jahia-Deploy-On-Site: system`, so Jahia turns it on
  in the system site when it installs the module: jContent offers a type, and Content Editor applies the form
  overrides of a module, only on a site where the module is on. A site that wants its own groups turns the module
  on. A site where it is off still gets the system groups that apply to it, through the API only
  ([054](054-a-site-where-the-module-is-disabled-shows-none-of-its-entries.md)).
- **A site domain merges by node name.** A domain under `page-level` of a site merges with the domain of the system site that has the same node name; another name is a domain of its own. The
  documentation says so.
  - The title of a domain is its `jcr:title` in the interface language, of the system site first, then of the
    site, then in English, then its node name
    ([044](044-rules-and-domains-take-their-title-from-jcr-title.md)).
  - The domains follow the order of the nodes in the JCR: the domains of the system site, then the domains that
    only the site holds, in its own order (`ContentGovernanceDomain.rank`).
- **A change to a group outdates the sites it applies to**, and only those
  ([016](016-issues-are-relevant-until-their-inputs-change.md)). The date of the last change of the groups of a
  site is the latest `jcr:lastModified` of the groups that the loader returns for it. A group moved from one site
  to another is a removal from the first and an addition to the second.
- **Removal.** The removal listener purges the issues of a removed node as a group when its path lies under
  `contents/content-governance/page-level` or `contents/content-governance/site-level` of a site, and as a main
  resource otherwise.
- **Disabling with purge deletes the tree.** The Module Manager offers to delete the content of the module
  when it is disabled on a site: that deletes the root and every group in that site, in both workspaces. On
  the system site the defaults do not come back. The documentation says so.

Open:

- A site that wants its own groups has no way to start its tree since 2026-12-17: nothing creates
  `contents/content-governance` in a site, and no creation menu offers `contentgovernance:root`, a hidden type.
- jContent 3.8.2 offers no way to reorder content folders: its tree sorts them by title, its list by column, and
  the Ordering field of Content Editor lists no folder. The order of the domains changes through the API, such as
  the `reorderChildren` mutation of the GraphQL API of Jahia. Not checked again for `contentgovernance:domain`.
- A view that gathers the groups of several domains, such as the GEO score of v1.
- A group moved to another site keeps its issues on the first site in the store, hidden, until the main resources
  are audited again or removed.

## The original

v1 seeds its rules into `/sites/systemsite/contents/content-governance/<domain>/<subdomain>/`, and a site adds
rules anywhere under its own `contents`. A rule outside the tree names its subdomain in a property, and a site
rule cannot reuse the id of a system rule. Five mechanisms say where a rule shows: its parent node, a `subdomain`
property, a layout JSON per site (`ccsmix:siteLayout.layout`), `counts` on a subdomain, and `sites` on domains,
subdomains and rules. Its seeder keeps a fingerprint of the values it wrote (`seedDigest`): a node nobody changed
takes the new values, and a deleted node comes back at the next start
([content-governance#79](https://github.com/Jahia/content-governance/issues/79)).

The first versions of v2 read the rules of the system site only, then of plain content folders of the system site
and of each site, at any depth, with domains as folder paths under `contents/content-governance`. The rule types
were droppable content under one category mixin, so the creation menu of a page area listed them. Nothing created
the tree: `dev/seed-rules.sh` seeded it on a development Jahia, and a ledger of the shipped rules was proposed.

## Why

Constraint 4 of the brief: contributors adapt Jahia's groups to their needs, and an upgrade must not undo that
work. Constraint 16: the tree where contributors write and move groups is the structure that the interface shows.

A page area and a content folder accept the same droppable types, and jContent lists them with the same query,
so only the type of the parent can keep groups out of pages. The developer chose the module types over
`jmix:hiddenType` with an action of the module, which would keep the categories but let paste and drag put a
group in a page. A lab on Jahia 8.2.4 showed the copy of module content on enable, site creation, import and
upgrade, the order of a `.started` patch before the copy into the system site, and the purge. Domains go in the
patch and not in the module content "so users can change the categories without Jahia reintroducing the default
ones on all updates".

A site team that owns its groups is a case that v1 already supports. A site group that named other sites would let
a site team write groups for sites it does not own, so the site of a group wins over `excludedSites`.
