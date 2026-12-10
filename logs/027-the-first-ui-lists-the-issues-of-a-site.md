# 027 — The first UI lists the issues of a site, grouped by rule, then by check

**Status:** accepted (2026-12-09); revised (2026-12-10) by [035](035-issues-group-by-content-or-by-rule-major-first.md), [036](036-a-check-is-labelled-by-the-property-of-its-rule-type.md), [037](037-the-browser-rates-a-main-resource-as-relevant-or-outdated.md) and [039](039-the-site-view-is-a-table-of-the-main-resources.md)

## Decision

- The first UI is one page in the **Additional** accordion of jContent: an `adminRoute` with the target
  `jcontent`, named "Content governance". It opens on the site and the content language that jContent
  has selected.
- The page lists the stored issues of the site: the issues of the site rules
  ([026](026-the-site-view-reads-the-stored-site-audit.md)), then the issues of every main resource, read
  1000 rows at a time from `mainResources`. It groups them by rule, in the order of `rules(siteKey)`, then
  by check id. Each check shows its count and its severity. Each issue shows its message in the interface
  language, its main resource, or the site, and a mark when its rule could not run in the latest audit
  ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)).
- The label of a rule comes from its `label` property through the GraphQL API of Jahia
  (`jcr.nodesById`): in the interface language, then in English, then the node name. The page needs no
  new query of content governance, and the Java is unchanged.
- The page has no filter, no action and no chart. It starts no audit.
- The module requires app-shell 4 (`app-shell=4.0` in `jahia-depends`) and builds its UI with Vite and
  `@jahia/vite-federation-plugin`, on the stack of [014](014-front-end-stack.md). Its texts ship in English
  and French ([015](015-every-text-is-translated.md)).

Declined:

- **The matrix of the site view** ([016](016-issues-are-relevant-until-their-inputs-change.md)), one row
  for each main resource and one column for each check. It is the target, but a list answers "what is
  wrong on this site" first, with less code.
- **A page of the administration of the site.** A contributor works in jContent, and the Additional
  accordion of jContent already follows the selected site and language.
- **A new query for the labels of the rules.** The GraphQL API of Jahia reads them already.

Open:

- A check has no label: the page shows its id, such as `tooShort`. The checks need translated labels in
  the resource bundles of their inspector.
- The rules seeded by `dev/seed-rules.sh` have an English label only, so a French reader sees it in
  English. How a rule shows in the interface language is open in [015](015-every-text-is-translated.md).
- A contributor who cannot read the rules in the system site sees their uuid instead of their label.
- The page reads every row of the site at once. A site with many main resources needs paging or the
  counts of the site view.
- The state of each main resource, relevant, outdated or not audited, does not show.

## The original

v1 shows the latest audit of a page in its panel ([016](016-issues-are-relevant-until-their-inputs-change.md)); how
it lists the issues of a whole site was not verified.

## Why

The prototype needs a first screen where a contributor reads the issues that the audits stored, to check
the API and the messages before the panel and the site view.
