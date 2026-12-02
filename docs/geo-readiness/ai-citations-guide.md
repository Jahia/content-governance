# The AI citations screen, for content authors

**jContent > Additional > SEO > AI citations** shows what AI answers do with the whole site, from
BotRank, and the report that a model writes on a click. The title reads *AI citations for site (site
name) - (language)*. It has up to five tabs: the four views of the AI citations, and **Report**.

The screen was **GEO readiness**, a dashboard of eleven panels. Each other panel moved or went away:

| Part of GEO readiness | Where it is now |
|---|---|
| Site score and its schedule | The site scan and its schedule are on **Additional > Site quality**. Its scores, by section, by template and by page, are on **Additional > Page quality**. |
| Invisible content, Internal links, Addresses | The site rules `geo.pagesReadable`, `geo.pagesLinked` and `geo.oneAddress` on Site quality. |
| Languages, Freshness | The site rules `geo.languagesCovered` and `geo.contentFresh` on Site quality. |
| Sitemap vs reality, robots.txt, llms.txt | The site rules `geo.sitemapMatches`, `geo.robotsPresent`, `geo.namedInRobots`, `geo.llmsPresent` and `geo.llmsLinksPublished` on Site quality. A finding on `robots.txt` or `llms.txt` opens the screen of the module that writes the file. |
| Structured data | Gone: the drawer shows the JSON-LD blocks that the page outputs. |
| The CSV and JSON exports | Page quality exports the scores of the scan, and Site quality exports the findings of the site rules. |

[`../site-quality.md`](../site-quality.md) states the site rules and the site scan. A companion guide
covers the drawer: [`drawer-guide.md`](drawer-guide.md).

## Who sees it

The entry appears on sites that enable Content Governance, for people who hold the **publish**
permission on the site. The server checks the same permission on every call behind the screen.

A site administrator can switch the **SEO & GEO** domain off for a site in **jContent > Additional >
Rules & domains**. The entry stays in the menu, but opening it then shows *Switched off for this
site*, and the server refuses the calls of the screen. The AI citations tabs follow their own switch,
the subdomain **AI citations**: switched off, the tabs are not shown, and **Report** stays alone.

## AI citations

What AI answers actually do with the site, from the last daily sync with BotRank. It is not a
readiness check: nothing here is computed from your pages, and nothing on it moves a score.
It needs the same **publish** permission as the rest of the screen. Until a site administrator
connects the site (**Site Settings > Content governance**), the group says *Not
connected to BotRank*. A line of dates at the top says when BotRank counted its latest answer, the
period, and when the site last synced.

BotRank counts citations, share and rank for the whole registrable domain (`blog.example.com` counts
under `example.com`, with any other site on that domain); the panel names the domain it shows.
*No comparison* on a figure means BotRank had no comparable previous 30 days, not that nothing
changed.

- **Overview**: the rank among cited sites as a badge, then the share of all citations in the
  project's AI answers (with its daily trend), the citations and the cited pages, each with its
  change. *What to read first* turns the figures into sentences: the gap to the site just above,
  how much the three most cited pages carry, cited addresses with no page, the best day. The brand
  visibility gauge sits beside it as context: an answer can mention the brand without citing any
  page of the site.
- **Ranking**: the sites just above and below, as bars of their share, the site highlighted; then
  the share per day, one bar per day the project received answers (empty when no answer cited any
  source), with the latest, average, best and lowest day.
- **Pages**: the 20 most cited addresses, each linked to its page in jContent when it matches one
  you can read. *No page matched* means the address resolves to no page; a site administrator can
  match it in Site Settings. Below, citations and cited pages per host, computed from the cited
  pages of each host; their share is an estimate.
- **Engines**: brand visibility per engine and per market, and the engines the project tracks with
  how often BotRank asks each one again.

## Report

This tab asks a model to read what the last site scan measured, and say what it adds up to. Content Governance calls no model itself: another module, such as the AI
Assistant, writes the report. The **Report** tab shows only while that module answers you on this
site. The module answers you when two things are true:

- A server administrator installs a module that writes the report, and gives it a model (see
  [`architecture.md`](architecture.md#the-geo-report-writer)).
- That module lets you use it on this site. Without this access, the tab says so.

Press **Write the report**. You get a verdict, a status per area, a ranked list of what to fix first
with who can fix it and how much effort, quick wins, and a now/next/later plan. **Export as
Markdown** and **Export as JSON** download it. Both files say that a model wrote the report, in a
form a program can read: the JSON has a `digitalSourceType` field, and the Markdown starts with
front matter that holds the same field with the provider, the model and the date. The value is the
IPTC term for content that a trained model created
(`http://cv.iptc.org/newscodes/digitalsourcetype/trainedAlgorithmicMedia`).

**What leaves the building:** scores, the names of failing checks, page paths and titles, and
counts. Content Governance gives them to the module that writes the report, and that module sends
them to its model. Never the text of your pages. It is written only when you ask, because each one
costs money. The report is written in your interface language; when a stored report was written in
another one, the tab says so.

## For site administrators: switches and BotRank

Both need the **site-admin** permission on the site. The server checks it again on every save.

**Switches.** **jContent > Additional > Rules & domains** shows one card per domain with an **On**/**Off** switch, and one
switch per subdomain. For **SEO & GEO** the subdomains are **AI citations**, **SEO**, **Score**,
**Content**, **Site files**, **Structured data** and **Crawler access**. Everything is on until someone
switches it off. With **SEO & GEO** switched off, the domain disappears from the drawer, the AI
citations screen says it is switched off, and the server refuses its calls and BotRank's; the subdomains
keep their own switch for when it comes back. A tab switched off disappears from the drawer. The **AI citations** switch
also hides the four AI citations tabs of the screen and pauses the site's daily BotRank sync: its runs
are skipped while the switch is off, and the first run after it is back on syncs again. Press **Save**; editors see the change the next time they open the drawer.

**BotRank.** **Site Settings > Content governance** connects the site to BotRank, which feeds the drawer's **AI citations** tab and the
**AI citations** screen.

- **BotRank connection**: the BotRank organisation whose data this site reads. The list holds the
  connections a server administrator created for this site (see
  [`architecture.md`](architecture.md#botrank-connections)); *No BotRank connection* means there is
  none yet, and *This connection cannot be used* names the problem of a broken one.
- **Project**: the BotRank project that tracks the questions about this site.
- **Hosts of the site**: the addresses the site is served on, comma-separated, at most 10. `www.`
  does not matter. Needed when the server name is `localhost`, as on Jahia Cloud.
- **Daily sync**, with its **Time** (HH:mm, Paris time; 06:30 by default, after BotRank's night
  runs).
- **Save** keeps the settings; **Sync now** starts a sync at once. It takes a few minutes on a large
  site.
- **Last sync**: its status, when it last completed, the latest AI answer BotRank counted, the next
  daily sync and how many pages have citations, with a note when the last sync had something to say.
- **Cited addresses not matched to a page**: addresses of the site that AI answers cite, but that no
  published page, vanity URL or mapping matches. Old addresses after a migration often end up here.
  **Match to a page** links one to a page; **Addresses matched by hand** lists them with **Remove**.
  A mapping counts from the next sync, in the language the settings screen was showing.

Editors never cause a call to BotRank: only the daily sync and **Sync now** do. The sync stops, and
turns **Daily sync** off, when the site no longer enables the module, when the GEO readiness section
or its **AI citations** tab is switched off, or when the administrator who saved the settings loses
**site-admin**. The note from the last sync says why, and a site administrator turns **Daily sync**
on and saves again to restart it. While the section or the **AI citations** tab is switched off,
this tab cannot read the site's BotRank settings and says so: switch them back on first.

---

**Screen or drawer?** The drawer shows the AI citations of one page. This screen shows them for the
whole site. For the exact definition of every check of a page, read [`checks.md`](checks.md).
