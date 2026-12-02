---
# Allowed version bumps: patch, minor, major
content-governance: minor
---

Added Site quality to jContent's Additional accordion, which shows the rules that check the whole site, such as llms.txt.

A site rule checks the whole site, not one page. The site rules run once per site: in the site scan of GEO
readiness, and when a site administrator clicks **Run the site rules** on the Site quality screen. The
screen lists their findings by domain, as the drawer lists the findings of a page. A finding of
`geo.llmsPresent` offers **Open Llms.txt**.

- `geo.robotsPresent`, `geo.llmsPresent` and `geo.namedInRobots` are site rules.
- The drawer of a page no longer shows these three rules: the Score of SEO & GEO counts fifteen checks, and
  Site files shows only whether the sitemap lists the page.
- The site score of GEO readiness no longer counts these three rules on each page.
- The GraphQL field `contentRules` gives `siteRule`, the query `siteRuleRun` gives the last run of a site, and
  the mutation `runSiteRules` runs the site rules.
