# 043 — The domains are the tabs and the sections of the panel and of the site view

**Status:** accepted (2026-12-10); revises [005](005-the-tree-is-the-layout.md),
[029](029-rules-live-in-the-content-folders-of-each-site.md) and
[035](035-issues-group-by-content-or-by-rule-major-first.md); its counts revised by
[046](046-the-api-pages-sorts-and-counts-the-main-resources.md); its tabs by
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md): By check only, none on the site view; its
counts by [056](056-counts-are-standard-chips-in-their-own-columns.md): chips; its seeded rules by
[055](055-the-title-of-a-rule-says-what-to-do.md): the forbidden terms are two rules; its tabs by
[057](057-the-panel-reads-quietly.md): one line that scrolls

## Decision

**The domain root.** The domains of a site are the folders under `contents/content-governance` of the site
and of the system site. The domain of a rule is the path of its folder from that root, such as `seo` or
`accessibility/forms`. A rule elsewhere in the content folders still loads and runs
([029](029-rules-live-in-the-content-folders-of-each-site.md)), and it has no domain, as a rule right in
`contents/content-governance` has none.

**Tabs.** The panel and the site view show one tab for each folder of the first level that holds a rule of
the site:

- A folder of the site and a folder of the system site with the same path are one tab. Its title is the
  `jcr:title` of the folder in the interface language, the system site first, then the site, then the
  English title, then the name of the folder ([044](044-rules-and-domains-take-their-title-from-jcr-title.md)).
- The tabs follow the order of the folders in the JCR: the folders of the system site, then the folders that
  only the site holds, in its own order.
- The rules with no domain show in a last tab, **Other rules**. The issues of a rule that `rules(siteKey)`
  does not return show there too.
- The label of a tab is its title and its counts: "Accessibility · 17 major · 4 minor". A tab with no issue
  shows its title only. Since [056](056-counts-are-standard-chips-in-their-own-columns.md), the counts are two
  chips after the title, and a screen reader reads "Accessibility, 17 major issues, 4 minor issues".
- The panel opens the first tab with a major issue, else the first tab with an issue. The choice of the
  contributor lasts until the panel or the page closes.

**Sections.** Every folder under the folder of a tab, at any depth, is a section of the tab, so that no rule
gets lost. Its title is the path of titles from the second level, such as "Forms › Labels", and it lists the
rules right in that folder. A rule right in the folder of the tab is a section of its own, with the rule as
its heading. The folder sections come first, in the order of the folders, a folder before its sub-folders;
then the rule sections, major first ([035](035-issues-group-by-content-or-by-rule-major-first.md)).

**The switch stays inside a tab.** "By content" lists the contents with issues of the rules of the tab,
with no sections. "By rule" lists the sections. A contributor who fixes accessibility reads which contents
fail it, and which rules fail: both questions of constraint 12 still hold inside one domain.

**The site view** groups the same way. The tabs sit above its two sections and filter them both: the site
rules of the tab, and the table of the main resources, whose counts, order and issues are those of the tab.
"By rule" shows the sections of the tab. The number of audited main resources stays the number for the site.

**The API.** `ContentGovernanceRule.domain` returns the path of the domain and its levels. Each level has
its name, its path, its `rank` among the folders of its parent, merged as the tabs are, and its
`title(interfaceLanguage)`. `rules(siteKey)` reads the folders of both sites once for the whole request. The
rules of a foreign audit return no domain: the browser does not need one.

Declined:

- **An "All" tab.** The panel shows the totals above the tabs, and a tab is one click away.
- **Tabs for the folders of the first level of `contents`.** The content folders of a site also hold its
  news, its events and its other content, and every such folder with one rule would become a tab.
- **Sections in "By content".** A section by content would repeat a content in each section of its rules.
- **Keeping the selected tab in the browser.** A tab that the contributor chose on one page has no meaning
  on the next one, whose major issues sit elsewhere.

Open:

- jContent 3.8.2 offers no way to reorder content folders: its tree sorts them by title, its list by column,
  and the Ordering field of Content Editor lists no folder. The order changes through the API, such as the
  `reorderChildren` mutation of the GraphQL API of Jahia.
- A tab shows no count while the panel waits for an audit, and the label of a tab is plain text: the counts
  have no color, unlike the chips of the totals. Settled by [056](056-counts-are-standard-chips-in-their-own-columns.md): a tab shows two
  chips.
- Many tabs wrap on two or three lines in the 440-pixel panel. Settled on 2026-12-11 by
  [057](057-the-panel-reads-quietly.md): the tabs stay on one line that scrolls sideways, and a side that
  hides tabs fades out.

## The original

v1 shows one tab per domain and one section per subdomain, from the tree of the system site merged with a
layout JSON per site (`ccsmix:siteLayout.layout`) that reorders, hides or adds them
([005](005-the-tree-is-the-layout.md)). A rule outside the tree names its subdomain in a property.

## Why

The developer found no domain in the interface: "Elements must meet minimum color contrast ratio thresholds
· Accessibility" named the rule, and nothing said which domain it belonged to. The domains are where
contributors write and move rules (constraint 16), so the interface reads the same tree they edit in
jContent, and needs no layout of its own. A fixed root keeps that tree small and apart from the other
content of the site.

## Revision (2026-12-10): four domains

The seed had eight domains, one per family of rules, so the panel showed eight tabs that wrapped over three
lines in 440 pixels. `dev/seed-rules.sh` now creates four domains, each with sections:

| Domain        | Sections                                            | Rules                                                                                |
| ------------- | --------------------------------------------------- | ------------------------------------------------------------------------------------ |
| Accessibility | Rendered page, Rich texts                           | axe, page HTML; rich text                                                            |
| SEO & GEO     | Tags and metadata, Site files, Content for crawlers | SEO metadata, SEO tags; sitemap, robots.txt and llms.txt; page read by AI assistants |
| Writing       | Readability, Wording, Translations                  | readability; forbidden terms, placeholder text; translations                         |
| Site health   | Links, Templates, Ecodesign                         | links; labels of the templates; ecodesign                                            |

Since [055](055-the-title-of-a-rule-says-what-to-do.md), the forbidden terms are two rules: vague calls to action and marketing words.

v1 had three domains: Page quality (Jahia health, links, accessibility, vitals, ecodesign), SEO & GEO and
Compliance (readability, terms, glossary, writing). v2 keeps SEO & GEO and its sections, minus those with no
ported rule (score, AI citations). Accessibility leaves Page quality for a tab of its own: it holds most of the
checks, and contributors fix most of its issues, where the rest of Page quality mostly goes to a developer.
Missing translations and placeholder text leave Jahia health for Writing, because the contributor fixes them in
the text. Structured data has no section: its checks belong to the rule of the tags of the page, and a rule
sits in one folder.
