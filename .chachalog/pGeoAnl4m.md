---
# Allowed version bumps: patch, minor, major
content-governance: minor
---

GEO readiness is now called **GEO analysis**, in jContent and in the names of its exports (`geo-analysis-<site>-<language>-<date>`).

Its dashboard shows **Overview** and **AI citations** by default. Three keys of `org.jahia.community.contentgovernance.drawer.cfg` show the other groups again: `SHOW_GEO_REACH` (Can a crawler reach it), `SHOW_GEO_USABLE` (Is what arrives usable) and `SHOW_GEO_FILES` (Site-level files). A server that already has its own copy of the file keeps it: add the keys to it.

The site scan also scores the published content items with an address of their own (`jmix:mainResource`, such as news items and articles), apart from the pages. A new **Content items** tab of **Overview** shows their score, their types and the items with findings, and the CSV export lists their findings under the area `items`. The lists of Overview (by section, by template, by type, items with findings) page for a large site. The site score stays the score of the pages. Run a scan once to see the content items.
