# 005 — The folder tree of the rules is the domain structure

**Status:** accepted (2026-12-04), revised on 2026-12-10

## Decision

The JCR tree that holds the rules reflects the domains they belong to. A contributor creates a rule in the
folder of its domain, and can move Jahia-shipped rules to reorganize them. The place of a node is the only
statement of where a rule belongs.

Open: the node type of a domain folder, its depth (fixed domain and subdomain, or any depth), and how a view
that gathers rules from several domains (such as v1's GEO score) fits.

## Revision

[043](043-domains-are-tabs-and-sections.md) settles the depth and the display: the domains are the folders
under `contents/content-governance` of a site and of the system site, at any depth. The folders of the first
level are the tabs of the panel and of the site view, and every deeper folder is a section of its tab. The
node type of a domain is `jnt:contentFolder`, and its title is its `jcr:title`
([044](044-rules-and-domains-take-their-title-from-jcr-title.md)). A view that gathers the rules of several
domains, such as the GEO score of v1, is still open.

## The original

Five mechanisms say where a rule shows:

- its parent node in the tree;
- a `subdomain` property, for rules outside the tree;
- a layout JSON per site (`ccsmix:siteLayout.layout`) that reorders and switches domains, subdomains and rules;
- `counts` on a subdomain, which counts rules of other subdomains;
- `sites` on domains, subdomains and rules.

A rule can show in two subdomains (for example `seo.title` in SEO and in the GEO score).

## Why

Constraint 16 of the brief. A single source of placement removes the merge logic between the tree and
the layout, and contributors see the structure in jContent as it is.
