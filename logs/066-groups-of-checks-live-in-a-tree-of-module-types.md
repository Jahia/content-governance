# 066 — Groups of checks live in a tree of module types, and the module seeds the system site once

**Status:** accepted (2026-12-15), not implemented; revises [004](004-rules-live-in-the-system-site.md),
[005](005-the-tree-is-the-layout.md), [006](006-upgrades-only-add-rules.md),
[029](029-rules-live-in-the-content-folders-of-each-site.md) and [043](043-domains-are-tabs-and-sections.md): a
domain has no sections

## Decision

- **A tree of module types.** `contents/content-governance` is a `contentgovernance:root`, which holds only
  `contentgovernance:domain` nodes, which hold only groups of checks. A group of checks is no longer
  `jmix:droppableContent`, so Page Builder, the Pages accordion of jContent, paste and drag cannot put one in
  a page. The root is droppable, which a site's `contents` requires, and `jmix:hiddenType`, so no creation menu
  offers it. The JCR refuses a group outside a domain, so the module drops its handling of orphan groups.
- **The cost: no categories.** A category of the type selector must be a droppable mixin, so the list of group
  types in a domain is flat, with its labels, icons and filter.
- **The site has a root of its own, with no domains (2026-12-16).** `contents/content-governance-site` is a
  `contentgovernance:siteRoot`, which holds the groups that run on the site directly. A group type is a page
  group or a site group by its supertype: a domain accepts only page groups and the site root only site groups,
  so each creation menu offers the right types, and the scope comes from the type, not from a property. The
  site audit is one page with a few checks, so it lists its groups without tabs; the site groups of the system
  site and of the site add up.
- **The root comes with the module.** `src/main/import/repository.xml` holds both roots under
  `modules/content-governance/contents`. Jahia copies it into a site when the module is enabled on it, when a
  site is created or imported with it, and at each upgrade of the module, and never overwrites a node that
  exists.
- **A patch seeds the system site once.** `01-default-groups.started.groovy` creates, in the system site, the
  roots when they are absent, the four domains and the 11 groups of [063](063-jahia-ships-one-rule-per-rule-type.md),
  with English and French titles. Jahia runs it once and records it; it does not run again on an upgrade, a
  restart, a reinstall or after a failure. Contributors own the domains and the groups afterwards: an upgrade
  never brings back one they renamed or deleted. A later release that adds a default group or domain adds a
  patch file. The name has no version prefix, which Jahia would compare to its own version.
- **A site domain merges by node name.** A site gets both roots, empty. A domain that a contributor creates in it
  merges with the domain of the system site that has the same node name, as before; another name is a tab of
  its own. The documentation says so.
- **Disabling with purge deletes the tree.** The Module Manager offers to delete the content of the module
  when it is disabled on a site: that deletes both roots and every group in that site, in both workspaces. On
  the system site the defaults do not come back. The documentation says so.

## The original

The rules lived in plain content folders, and the rule types were droppable content under one category mixin,
so the creation menu of a page area listed them. Nothing created the tree: `dev/seed-rules.sh` seeded it on a
development Jahia, and [006](006-upgrades-only-add-rules.md) proposed a ledger of the shipped rules.

## Why

A page area and a content folder accept the same droppable types, and jContent lists them with the same query,
so only the type of the parent can keep groups out of pages. The developer chose the module types over
`jmix:hiddenType` with an action of the module, which would keep the categories but let paste and drag put a
group in a page. A lab on Jahia 8.2.4 showed the copy of module content on enable, site creation, import and
upgrade, the order of a `.started` patch before the copy into the system site, and the purge. Domains go in the
patch and not in the module content "so users can change the categories without Jahia reintroducing the default
ones on all updates".
