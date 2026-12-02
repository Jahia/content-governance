# The GEO analysis dashboard, for content authors

The GEO analysis section of the drawer answers for one page. This dashboard answers for the whole
site: where it is weak for AI crawlers, which template is to blame, and what the two files that
speak for the site currently say.

Open it in jContent under **Additional > SEO > GEO analysis**. The title reads *GEO analysis for
site (site name) - (language)*. Eleven panels in four groups, the written report among them, measure
one language at a time. A fifth group, **AI citations**, shows what AI answers do with the site,
from BotRank.

A companion guide covers the drawer: [`drawer-guide.md`](drawer-guide.md).

Every tab is laid out the same way: a title and what the tab is for, the dates of the data as small
pills, then one card per section. The numbers that matter come first, in large type, coloured
green, amber or red only when the tab itself judges them.

## Three things that explain everything else

- **Most of it is instant, one part is not.** Nearly every panel is a question put to the content
  store, so it answers as soon as you open it. Only the site score needs to fetch every page, which
  is why it has a **Scan now** button and a schedule.
- **It covers one language at a time.** The language in the title is the one being measured. A
  second language needs its own scan, and a language nobody has scanned reports as *not measured*,
  which is not the same as scoring badly.
- **It is read-only except in one place.** Only the `robots.txt` panel writes anything; it shows
  the exact change first and needs a second click. `llms.txt` is shown read only.

## Exporting the findings

**Export CSV** and **Export JSON**, at the top right, download what the last site scan found, so
the findings can go to a spreadsheet, a ticket or another tool. Both read the scan when you click,
so a scan run from the **Site score** tab since the page opened is the one you get. They stay
greyed out until the site has been scanned in this language.

- **CSV**: one row per finding, with these columns: `area` (`score`, `sitemap`, `links`,
  `addresses`, `llms`, `freshness`), `finding` (the check or kind, as a code that is the same in
  every language), `findingLabel` (its name in your interface language), `severity` (score checks
  only), `title`, `jcrPath`, `url` and `detail`. The file opens in a spreadsheet with its accents
  intact, and a cell that would start a formula is prefixed with a quote.
- **JSON**: the whole stored scan as the server returns it, with the site key and the time the scan
  finished (`producedAt`).

The files are named `geo-readiness-<site>-<language>-<date of the scan>`. The panels that answer
when you open them (invisible content, languages, structured data, AI citations) are not part of
the scan and are not in the files; the written report has its own **Export as Markdown** and
**Export as JSON**.

## Who sees it

The entry appears on sites that enable Content Governance, for people who hold the **publish**
permission on the site. Without it the dashboard does not appear, and nor do the two file editors.
That is deliberate: these settings affect every page. The server checks the same permission on
every call behind the screen.

A site administrator can switch the **SEO & GEO** domain off for a site in **jContent > Additional > Content governance > Rules & domains**.
The entry stays in the menu, but opening it then shows *Switched off for this site*, and the server
refuses the dashboard's calls. The **AI citations** group follows its own switch, the subdomain **AI
citations**: switched off, the group is not shown.

## Overview

### Site score

The summary of everything else. A headline such as *78% of checks pass across the site*, with the
movement since the last run (*up 4 points since the last run*), so you can tell whether things are
getting better.

Underneath: how many pages were scored, how many have a critical failure, and how many no visitor
can read. Then a breakdown **By section**, so you can see one part of the site dragging the average
down rather than guessing.

There is also a list of the pages with findings, drawn as a grid of pages and checks, and a
**By template** card. This is the panel that answers "is it me or the template?". When a check
fails on nearly every page a template renders, it is reported against the template, not the
author.

**The scan.** Press **Scan now** for an immediate run, or set a schedule: **Scheduled scan** turns
it on, **When to scan** picks the frequency and time with dropdowns (server time), **What to scan**
takes the whole site or one branch, and **Save schedule** keeps it. A run fetches every published
page once, so it takes a while and shows progress as it goes. It covers one language and stops at
2000 pages, so a large site needs the schedule rather than the button. A running scan appears in
the administration job list. After an upgrade from GEO Readiness the schedule is off, with a note
saying so: the module switches it off the first time it starts on the site's existing data, and
**Save schedule** turns it back on.

The site score counts 17 checks where the drawer counts 18: comparing what a crawler receives with
what a browser receives needs a second fetch of each page, so that check stays in the drawer. Both
report the same failures.

### Content items

The published contents that have an address of their own (`jmix:mainResource`), such as news items
and articles. The site scan scores them with the checks of a page, after the pages, and keeps them
apart: the site score stays the score of the pages. The tab shows the share of the checks that pass
on them, their score by type, and the items that failed a check, one cell per item and check. Every
list pages once it is long, ten to a hundred rows at a time. A scan stored before content items were
scored shows nothing here: run a scan once in **Site score**.

### Report

Everything else on this dashboard is measured. This tab asks a model to read those measurements and
say what they add up to. Content Governance calls no model itself: another module, such as the AI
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

## Can a crawler reach it

Shown where a server administrator shows it (`SHOW_GEO_REACH` in
`org.jahia.community.contentgovernance.drawer.cfg`), as are **Is what arrives usable** (`SHOW_GEO_USABLE`)
and **Site-level files** (`SHOW_GEO_FILES`). By default the dashboard shows **Overview** and **AI citations**.

### Invisible content

A crawler served a login form gets a perfectly successful response and reports success. Only the
content store knows the page was never readable.

Press **Scan the site**. You get *N of M published pages can be read by a visitor with no account*,
and the rest split into **Probably not intended** and **Closed on purpose**. A members' area is not
a defect; a press release nobody can open is.

Start here when the site score looks bad for no obvious reason. A page in this list fails
everything downstream.

### Internal links

A crawler can report what it found. It cannot report what it missed, because it never knew the page
existed. This compares everything published against everything actually linked.

Two findings. **Orphan pages**: nothing links to them and the sitemap does not list them, so nothing
will ever find them. **Weakly linked**: reachable only through a menu that lists everything, or only
through the sitemap.

Navigation links and body-content links are counted separately on purpose. Being in a menu that
lists every page is not the same as somebody choosing to link to you, and crawlers weigh them
differently too.

Needs a site scan, because the links are read from the rendered pages.

### Addresses

Every alternative address a page answers on, taken from Jahia's own vanity URL list rather than
guessed by crawling.

What it looks for: an alias filed under a language the site does not serve, which returns a
not-found to everybody; one page live on several addresses, which splits its reputation; and a page
with aliases but nothing saying which address is the real one.

If the site uses no vanity URLs, it says so and there is nothing to do.

## Is what arrives usable

### Structured data

Structured data tells a machine "this is an article, published then, written by them". This panel
is where a content type is mapped to its schema.org meaning, once, so every item of that type
produces it.

Nothing is guessed: a type is whatever the person who defines it says it is. Required properties
with no source in the content model are named rather than invented, and a value that would
contradict the page is reported instead of emitted. An address split into its schema.org fields
(street, postal code, town, country) and a pair of coordinates count as a source. When the
properties of a type point to a better fit, such as a store with an address, a telephone and opening
hours, the panel suggests `LocalBusiness` with a **Use LocalBusiness** button that puts it in the
mapping; **SAVE MAPPING** keeps it. **Deliberately none** marks a type that should not produce
structured data, so it stops being reported as unmapped.

Nothing is written into your pages. The **SEO** section of the drawer shows the JSON-LD blocks that the
page outputs, folded under its JSON-LD line, and no snippet generated from this mapping.

### Languages

One figure for the whole site hides the market that is failing. This puts every language the site
declares next to each other.

Per language: how many items are published out of the total, the percentage covered, how many were
never translated, and the score where one exists. A language with no scan says *not measured*,
which is not a zero, and the panel is careful about the difference.

### Freshness

Dates taken from the content store, not from whatever date a page chooses to display. You pick the
threshold in **Flag a group when nothing in it has changed in**: 3 months, 6 months, a year or two
years.

It groups rather than ranks, which matters: a legal notice that has not moved in two years is fine,
and a news section in the same state is not. A group is flagged only when its *newest* item is past
your threshold.

Then **Every page, oldest first**, with its type, its section and when it last changed. Each row
opens in jContent.

## Site-level files

### Sitemap vs reality

Every entry in the sitemap is resolved back to real content rather than fetched, so checking costs
the site nothing however large it is. **CHECK NOW** runs it at once; the scheduled scan refreshes it
too.

It finds: published pages the sitemap never mentions, entries pointing at nothing, dates that
disagree with the content's real date, pages advertised while their own markup says to ignore them,
and pages listed at an address the site redirects away from.

### robots.txt - read only

The `robots.txt` this site publishes, as the `robots` module stores it. It is written in that module's
own screen: **Edit in Robots.txt** opens **Additional > SEO > Robots.txt**. Content Governance never
writes it.

A row per AI crawler with the stance the file takes on it, **Allow** or **Block**, whether the file
names it or it falls under the wildcard, and what blocking it costs you. Roughly half of them answer
people's questions, so refusing one takes you out of that assistant's replies; the others only train
models, so refusing those costs no visibility at all. **Check what the server does** fetches the home
page as each crawler, to see whether the server honours the file.

If the site has no robots.txt yet, the tab says so and points to the robots module.

### llms.txt - read only

The `llms.txt` this site publishes, as the `llms` module serves it from the live workspace. It is
written in that module's own screen: **Edit in Llms.txt** opens **Additional > SEO > Llms.txt**.
Which pages the file lists is the author's choice, so nothing here proposes pages to add.

What the tab checks, from the last scan, is that each link of the file to this site still leads to
a published page. A link whose page moved (its old address now redirects) or that is no longer
published is listed with the reason. Links to other sites are not judged.

When the `llms` module is not enabled on the site, the tab says so; when it is enabled but nothing
has been written yet, or only its placeholder is published, the tab says that too.

## AI citations

What AI answers actually do with the site, from the last daily sync with BotRank. It is not a
readiness check: nothing here is computed from your pages, and nothing on it moves the site score.
It needs the same **publish** permission as the rest of the dashboard. Until a site administrator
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

## A sensible order

1. **Invisible content first.** A page no stranger can read fails everything else, so fixing these
   moves the score most.
2. **Then the site score by section.** Find the section dragging the average down rather than
   working page by page.
3. **Check whether it is the template.** If the same check fails across a whole template, one
   change fixes hundreds of pages and none of them are yours.
4. **Then internal links and the sitemap.** Pages nothing points at are invisible however good they
   are.
5. **Freshness and languages last.** These are planning tools: they tell you where to spend next
   quarter, not what is broken today.

### Before you change robots.txt

It applies to the **whole site**, not the page you came from, and blocking a crawler that answers
people's questions removes you from that assistant's replies. The panel tells you which are which.
Worth a conversation rather than a quick toggle.

## For site administrators: switches and BotRank

Both need the **site-admin** permission on the site. The server checks it again on every save.

**Switches.** **jContent > Additional > Content governance > Rules & domains** shows one card per domain with an **On**/**Off** switch, and one
switch per subdomain. For **SEO & GEO** the subdomains are **AI citations**, **SEO**, **Score**,
**Content**, **Site files** and **Crawler access**. Everything is on until someone
switches it off. With **SEO & GEO** switched off, the domain disappears from the drawer, the dashboard
says it is switched off, and the server refuses the dashboard's and BotRank's calls; the subdomains
keep their own switch for when it comes back. A tab switched off disappears from the drawer. The **AI citations** switch
also hides the dashboard's **AI citations** group and pauses the site's daily BotRank sync: its runs
are skipped while the switch is off, and the first run after it is back on syncs again. Press **Save**; editors see the change the next time they open the drawer.

**BotRank.** **Site Settings > Content governance** connects the site to BotRank, which feeds the drawer's **AI citations** tab and the
dashboard's **AI citations** group.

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
turns **Daily sync** off, when the site no longer enables the module, when the GEO analysis section
or its **AI citations** tab is switched off, or when the administrator who saved the settings loses
**site-admin**. The note from the last sync says why, and a site administrator turns **Daily sync**
on and saves again to restart it. While the section or the **AI citations** tab is switched off,
this tab cannot read the site's BotRank settings and says so: switch them back on first.

---

**Dashboard or drawer?** The drawer checks one page, live, each time you run it. The dashboard
covers the whole site from the last scan. If the two disagree, the scan is probably old: run it
again.

Some lists are capped so a very large site stays usable, and only one of them says so on screen. If
a list looks suspiciously round, it may have been cut. For the exact definition of every check and
every site-level comparison, read [`checks.md`](checks.md).
