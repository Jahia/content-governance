# Site quality

**jContent > Additional > Site quality** shows what the site rules found on the whole site. A site rule
checks the whole site and not one page. Example: `geo.llmsPresent` checks that the site serves
`/llms.txt`, and the answer is the same on every page. The drawer of a page shows no finding of a site
rule.

The screen also holds the site scan: **Scan now** and its schedule. The scan fetches every published
page once and scores it, and its scores show on Page quality. Some site rules read what the scan
found on every page. Example: `geo.pagesLinked` lists the published pages that no page links to.

## What the screen shows

The screen lists the site rules that the site keeps on, by domain and subdomain, in the order of the
layout of the site. The drawer shows the findings of a page in the same order.

Each site rule shows one of three states:

- **Failed**: a card with the severity, the title and the advice of the rule. Each finding of the card
  gives what the check read and where, such as `404` at `https://www.example.com/llms.txt`.
- **Passed**: one line in the fold of the passed rules of the subdomain.
- **Not checked**: the last run did not check the rule. Either a site administrator switched the rule
  on after the run, or the rule reads the site scan and no scan has finished yet. The next run checks
  the rule.

A finding offers the actions that "Fixed by" picks, as in the drawer. A finding of a rule that an
administrator fixes opens the screen that fixes it. Example: a finding of `geo.llmsPresent` opens
**Additional > SEO > Llms.txt** when the module llms is on the site.

**Export CSV** gives one row per finding of a failed site rule: its domain, subdomain, rule, severity,
title, finding, problem and context. **Export JSON** gives the last run as the server stores it.

## When the site rules run

The site rules run once per site, at two moments:

- The site scan runs them once per scan, after it stored its reports. A scheduled scan and a click on
  **Scan now** both run them.
- A site administrator clicks **Run the site rules** on the Site quality screen. The rules of the scan
  then read the last scan that finished, whatever its language.

Each run replaces the last run of the site. The screen shows the date of the last run.

## The site scan

The card **Site scan** of the screen shows the state of the scan in the language of jContent: a scan
in progress with its count of pages, the last scan, the next scheduled scan, and a failed scan.
**Scan now** scans the site in the request, which suits a small site. The schedule runs a scan with a
Quartz cron expression, on the whole site or on one branch. Each language needs its own schedule.

A scan does three things:

1. It fetches every published page once, as the AI crawler GPTBot, and scores it with the checks of
   GEO readiness. Page quality shows the scores, by section, by template and by page.
2. It stores six reports of the site: the sitemap against the published pages, the links between the
   pages, the addresses of the pages, the age of the content, the links of `llms.txt`, and the pages
   that a visitor with no account cannot read.
3. It runs the site rules, which read the files of the site and these reports.

The card needs the permission `publish` on the site, as the scan always did. A reader without it does
not see the card.

## Who sees what

| Action | Permission on the site |
|---|---|
| Read the screen and the last run | `jContentAccess`, the permission of Page quality |
| Run the site rules from the screen | `site-admin` |

The server checks both permissions, and the module must be on the site.

## The site rules that Content Governance ships

| Rule | Subdomain | Fails when |
|---|---|---|
| `geo.robotsPresent` | `geo.files` Site files | The site serves no `/robots.txt`. |
| `geo.llmsPresent` | `geo.files` Site files | The site serves no `/llms.txt`, or serves an HTML page at that address. |
| `geo.namedInRobots` | `geo.crawlers` Crawler access | The `robots.txt` file of the site names no AI crawler. |
| `geo.pagesReadable` | `geo.crawlers` Crawler access | A published page cannot be read by a visitor with no account, by mistake: a closed page in an open section, or a visibility condition. A branch closed as a whole and a noindex page are on purpose, and give no finding. |
| `geo.pagesLinked` | `geo.crawlers` Crawler access | No page links to a published page, and the sitemap does not list it. |
| `geo.oneAddress` | `geo.crawlers` Crawler access | A page answers at several addresses in one language, its canonical tag names no address or another one, or an address is in a language that the site does not serve. |
| `geo.languagesCovered` | `geo.content` Content | A language of the site translates a smaller share of the pages than the minimum of the rule, 90 % by default. |
| `geo.contentFresh` | `geo.content` Content | Published content has not changed for more days than the maximum of the rule, 365 by default. |
| `geo.sitemapMatches` | `geo.files` Site files | The site serves no sitemap, or the sitemap misses a published page, lists an address that no published page answers, lists a redirect or a noindex page, or gives a wrong date. |
| `geo.llmsLinksPublished` | `geo.files` Site files | A link of the served `llms.txt` leads to a page that moved or is no longer published. |

The last five rules read the reports of the site scan, and `geo.languagesCovered` reads the
translations from the repository. A finding of these rules names a page or an address, and its
values name its problem, such as `notLinked`: the screen words it in the language of the editor, such
as "No page links to Products, and the sitemap does not list it". The result counts every finding in
its value `count`, and keeps the first 50.

A site switches a site rule off in **Additional > Rules & domains**, as it switches off any other
rule. The Rules & domains screen lists the site rules with the other rules.

## How it works

A site rule is a code rule whose check runs in the scope `SITE` of `ContentCheck.Scope` only. A check
of every scope, such as `threshold`, makes no site rule. The GraphQL field `contentRules` marks a site
rule with `siteRule: true`. The drawer leaves out every rule with
`siteRule: true`.

The classes:

| Class | Role |
|---|---|
| `site/SiteRules` | The OSGi service that runs the site rules of a site and keeps the last run. |
| `site/SiteRun` | One run: when it ended, and the result of each site rule that ran. |
| `geo/check/GeoSiteChecks` | The checks of the three site rules on `robots.txt` and `llms.txt`. |
| `geo/check/ScanSiteChecks` | The checks of the seven site rules that read the site scan or the translations. |
| `geo/check/SiteScorer` | The site scan, which stores its reports and then runs the site rules once per scan. |

`SiteRules.run` gives `CheckRegistry` an input of the scope `SITE` that names the site and holds no
text. The registry runs the site rules of the site, and no other rule. The checks of
`GeoSiteChecks` read the files of the site from the fact `content-governance:siteFiles`, which the site
scan gives. Without that fact, the first check of the run fetches `robots.txt`, `llms.txt` and
`llms-full.txt` at the address of the site. The other checks of the run read that fetch.

The checks of `ScanSiteChecks` read the stored scan from the fact `content-governance:siteScan`, which
the site scan gives once it stored its reports. Without that fact, they read the last scan of the site
that finished (`ScanStore.lastScanLanguage`). With no scan, or with a scan that stored no report for a
rule, the check gives no result, and the screen shows the rule as not checked. A scan stored by a
version before 2.0.0 has no report of the pages that no visitor can read, so `geo.pagesReadable` waits
for the next scan.

The last run sits on the node `/sites/<key>/content-governance/site-rules`, under the private node of
the module, which only system sessions reach. The node holds two properties:

- `ranAt`: the date of the run.
- `results`: a JSON array of the results, with their values and findings.

The front end is in `src/javascript/site/`. `siteRules.js` holds the queries and the function that
places the results in the domains of the site. `SiteQuality.jsx` draws the screen with the cards of the
drawer. `SiteScan.jsx` draws the card of the site scan, with `CronBuilder.jsx`, and calls the servlet
`/modules/content-governance/geo/site-scan` (actions `scanStatus`, `runScan` and `saveSchedule`).
`exportSiteRules.js` builds the two exports.

### The GraphQL API

```graphql
query {
  contentGovernance {
    siteRuleRun(siteKey: "mysite") {
      ranAt
      results { ruleId passed values findings { text context } }
    }
  }
}

mutation {
  contentGovernance {
    runSiteRules(siteKey: "mysite") { ranAt results { ruleId passed } }
  }
}
```

`siteRuleRun` gives null while the site rules never ran on the site.

### A site rule from another module

Another module adds a site rule with a check whose only scope is `Scope.SITE`, and a rule file that names
that check as its evaluator. The input of the check names the site, and `CheckInput.siteKey()` gives
its key. Example: a check `acme.cookieBanner` fetches the home page of the site and gives a finding
when the page shows no cookie banner. The Site quality screen then shows the findings of
`acme.cookieBanner`, and no page shows them.
