# 005 — The folder tree of the rules is the domain structure

**Status:** accepted (2026-12-04)

## Decision

The JCR tree that holds the rules reflects the domains they belong to. A contributor creates a rule in the
folder of its domain, and can move Jahia-shipped rules to reorganize them. The place of a node is the only
statement of where a rule belongs.

Open: the node type of a domain folder, its depth (fixed domain and subdomain, or any depth), and how a view
that gathers rules from several domains (such as v1's GEO score) fits.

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
