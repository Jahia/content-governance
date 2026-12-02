---
# Allowed version bumps: patch, minor, major
content-governance: major
---

Replaced GEO readiness with AI citations, and moved the site scan and its findings to Site quality and Page quality.

**Additional > SEO > AI citations** keeps the AI citations of BotRank and the written report. The site scan and its
schedule are on **Site quality**, and the scores of the scan, with their exports, are on **Page quality**.

- Seven site rules replace the other panels: pages that no visitor can read, pages that no page links to, pages with
  several addresses, languages that translate too few pages, old content, the sitemap, and the links of llms.txt.
- The Structured data tab and its schema.org mapping are gone: the drawer shows the JSON-LD that the page outputs.
- The robots.txt editor is gone: a finding on robots.txt opens the Robots.txt screen of the robots module.
- The servlet `geo/site-files` is gone, and `geo/site-scan` keeps only the actions of the scan and its schedule.
