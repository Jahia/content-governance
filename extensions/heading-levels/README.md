# Content Governance Heading Levels

This module adds the rules of the headings to Content Governance. It is a module of this repository, and
it releases with Content Governance, at the same version.

Example: a page goes from an `h2` to an `h4`. With this module, the drawer reports "1 heading skips a level"
in **Page quality > Accessibility**. The tool `audit.accessibility` reports the same finding with its WCAG
criterion 1.3.1. Without this module, Content Governance checks no heading.

## The rules

Four rules run on the server, on the HTML that Jahia renders. The drawer, the tools for AI agents and the
GEO score get them.

| Rule | Scope | WCAG 2.2 | What the rule reports |
| -- | -- | -- | -- |
| `html.headingLevelSkipped` | item | 1.3.1 | A heading is more than one level below the heading before it. |
| `html.headingEmpty` | item | 2.4.6 | A heading has no text and no image with a text alternative. |
| `html.headingH1Missing` | page | 1.3.1 | The page has headings, and none of them is an `h1`. |
| `html.headingH1Multiple` | page | 1.3.1 | The page has more than one `h1`. |

A rule with the scope `page` does not run on one content item. On a content item, the first heading of
the item is not compared with the headings of the page.

Four rules run in the browser, on the preview of the page that the drawer shows. axe-core applies them,
with the check of Content Governance whose evaluator is `axe`. axe-core reads the outline that a screen
reader gets. It skips a heading that CSS hides, and it reads an element with `role="heading"` and its
`aria-level`.

| Rule | On by default | What the rule reports |
| -- | -- | -- |
| `axe.heading-order` | yes | A heading is more than one level below the heading before it. |
| `axe.empty-heading` | yes | A heading has no text that a screen reader can read. |
| `axe.page-has-heading-one` | yes | The page has no level-one heading. |
| `axe.p-as-heading` | no | A paragraph looks like a heading through its style only. |

A site administrator switches a rule off in **jContent > Additional > Rules & domains**. Example: a
site that keeps the server rules switches off `axe.heading-order`, so a skipped level shows once.

## Install

Install `content-governance` first, then `content-governance-heading-levels-<version>.jar`, at the same
version. Then enable the module on each site that uses Content Governance. Open **Administration > Server >
Modules and Extensions > Modules**, then **Content Governance Heading Levels**, and enable it under **Usage
in sites**.

Content Governance applies the rules of a module only on a site that enables that module. Example: a site
that enables Content Governance and not this module gets no rule of the headings.

The module needs no configuration: its rules follow the layout of each site, in the subdomain
`accessibility`.

## Upgrade from Content Governance 1.11 or earlier

Up to 1.11, Content Governance shipped these eight rules. The nodes of the rules stay in the tree of
the system site, under `contents/content-governance/quality/accessibility`:

- Content Governance removes the node of a rule that nobody changed. This module adds it again when it
  starts.
- Content Governance marks the node of a rule that an administrator changed as retired. This module
  takes the node over when it starts, removes the mark and keeps the values of the administrator.

Install this module in the same upgrade, and enable it on each site that enables Content Governance. Until
then, the drawer of that site shows no heading rule, and its GEO score has no check `singleH1`.

## How it works

The module is an example of a module that extends Content Governance:

- It ships its rules with the manifest header `Jahia-Content-Rules`
  ([the catalog](../../docs/content-rules/catalog.md#how-a-module-ships-rules)).
- It registers one `ContentCheck` per server rule, from the package `check.spi` 1.3 of Content Governance
  ([the catalog](../../docs/content-rules/catalog.md#how-a-module-adds-a-check)). Each finding gives its
  WCAG criterion and its scope in its values.
- Its axe-core rules need no code: the axe-core check of Content Governance runs every rule whose
  evaluator is `axe`, whatever module ships it.

`mvn clean install` at the root of the repository builds it, with its unit tests.
