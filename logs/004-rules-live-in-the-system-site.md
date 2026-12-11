# 004 — Rules live in the system site only

**Status:** accepted (2026-12-04), revised (2026-12-10) by [029](029-rules-live-in-the-content-folders-of-each-site.md);
`sites` revised by [058](058-a-system-rule-names-the-sites-it-skips.md): a system rule names the sites it excludes

## Revision

The merge that this decision left for later is done ([029](029-rules-live-in-the-content-folders-of-each-site.md)).
A site reads the rules of its own content folders and the rules of the content folders of the system site
that apply to it. A rule of a site applies to that site only, whatever its `sites` property names. The rules
of the system site keep the model below. Since [058](058-a-system-rule-names-the-sites-it-skips.md), `excludedSites` replaces
`sites`: a system rule applies to every site except the sites it excludes, and a site rule ignores the field. The editorial frame is not part of that change.

The reason: contributors create rules where jContent lets them, in the content folders of their site, and a
rule created in Digitall loaded nowhere. The system site also did not offer the rule types, because the
module was not on in it.

## Decision

Rules live in content folders of the system site. A rule applies to the sites its `sites` property names.
Since [058](058-a-system-rule-names-the-sites-it-skips.md), it applies to every site except the sites that its `excludedSites`
property names.
Teams control who changes which rules with JCR permissions on the folders.

If this permission model proves too coarse, for example when a site team must own rules that the system
site admins should not manage, we will read rules from the system site and from each site's content
folders, and merge the two sets. That is not part of the prototype.

The editorial frame follows the same model. The team asked whether sites need their own glossary and
target audience, and so whether the frame should be managed apart from the rules. It should not: the frame
starts global, and site-specific frames come with the same future merge of global and site content.

## The original

v1 seeds rules into `/sites/systemsite/contents/content-governance/<domain>/<subdomain>/`. A site also adds
its own rules anywhere under its `contents` (such as `contents/content-governance/ai-assistant/rules`).
Those rules name their subdomain in a property, because they are outside the tree. A site rule cannot reuse
the id of a system-site rule.

## Why

One location keeps the prototype simple and makes the tree the only source of placement
([005](005-the-tree-is-the-layout.md)). The merge stays possible later because rules already carry a
`sites` property. Since [058](058-a-system-rule-names-the-sites-it-skips.md), `excludedSites`.
