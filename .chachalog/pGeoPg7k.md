---
# Allowed version bumps: patch, minor, major
content-governance: minor
---

The GEO sections of the drawer now show what concerns the open page only.

**Site files** checks whether the page is listed in the `llms.txt` and the `llms-full.txt` that cover it (the files of the site and of the sections above the page), as the llms module publishes them, besides the sitemap. A page that a file does not list is a Moderate finding; a link to the Markdown version of the page counts. The section no longer points to the site-wide files.

The **Structured data** section is gone: the JSON-LD blocks that the page outputs fold under the JSON-LD line of **SEO**, with the same cards and Copy button.

The `robots.txt` tab of the GEO readiness dashboard is read only: it shows the published file and each AI crawler's stance, and **Edit in Robots.txt** opens the robots module's screen. Content Governance no longer writes `robots.txt`, as it already did not write `llms.txt`. The Score section no longer says whether `llms.txt` lists the page: Site files does.
