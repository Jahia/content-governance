---
# Allowed version bumps: patch, minor, major
content-governance: major
---

Moved the rules of the headings to the new module content-governance-heading-levels, which releases with this module.

The repository now holds Content Governance and the modules that extend it, and they share one version.
The first of them, **content-governance-heading-levels**, ships the eight rules of the headings that
Content Governance shipped up to now:

- on the server: `html.headingLevelSkipped`, `html.headingEmpty`, `html.headingH1Missing` and
  `html.headingH1Multiple`;
- in the browser, through axe-core: `axe.heading-order`, `axe.empty-heading`, `axe.page-has-heading-one`
  and `axe.p-as-heading`.

Install `content-governance-heading-levels` with this version, and enable it on each site that uses
Content Governance, to keep these rules. A site gets the rules of a module only when it enables that
module. A rule that an
administrator changed keeps its values. Without the module, the drawer checks no heading, and the GEO
score has no check `singleH1`. The tool `audit.accessibility` now gives the WCAG criterion of a finding
that another module's check reports.
