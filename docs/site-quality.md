# Site quality

**jContent > Additional > Content governance > Site quality** shows what the site rules found on the whole site. A site rule
checks the whole site and not one page. Example: `geo.llmsPresent` checks that the site serves
`/llms.txt`, and the answer is the same on every page. The drawer of a page shows no finding of a site
rule.

## What the screen shows

The screen lists the site rules that the site keeps on, by domain and subdomain, in the order of the
layout of the site. The drawer shows the findings of a page in the same order.

Each site rule shows one of three states:

- **Failed**: a card with the severity, the title and the advice of the rule. Each finding of the card
  gives what the check read and where, such as `404` at `https://www.example.com/llms.txt`.
- **Passed**: one line in the fold of the passed rules of the subdomain.
- **Not checked**: the last run did not check the rule, because a site administrator switched the rule
  on after the run. The next run checks the rule.

A finding offers the actions that "Fixed by" picks, as in the drawer. A finding of a rule that an
administrator fixes opens the screen that fixes it. Example: a finding of `geo.llmsPresent` opens
**Additional > SEO > Llms.txt** when the module llms is on the site.

## When the site rules run

The site rules run once per site, at two moments:

- The site scan of GEO analysis runs them once per scan, on the files of the site that the scan
  fetched. A scheduled scan and a scan that an editor starts from **Additional > SEO > GEO analysis**
  both run them.
- A site administrator clicks **Run the site rules** on the Site quality screen.

Each run replaces the last run of the site. The screen shows the date of the last run.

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

A site switches a site rule off in **Additional > Content governance > Rules & domains**, as it switches off any other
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
| `geo/check/GeoSiteChecks` | The checks of the three site rules of GEO analysis. |
| `geo/check/SiteScorer` | The site scan, which runs the site rules once per scan. |

`SiteRules.run` gives `CheckRegistry` an input of the scope `SITE` that names the site and holds no
text. The registry runs the site rules of the site, and no other rule. The checks of
`GeoSiteChecks` read the files of the site from the fact `content-governance:siteFiles`, which the site
scan gives. Without that fact, the first check of the run fetches `robots.txt`, `llms.txt` and
`llms-full.txt` at the address of the site. The other checks of the run read that fetch.

The last run sits on the node `/sites/<key>/content-governance/site-rules`, under the private node of
the module, which only system sessions reach. The node holds two properties:

- `ranAt`: the date of the run.
- `results`: a JSON array of the results, with their values and findings.

The front end is in `src/javascript/site/`. `siteRules.js` holds the queries and the function that
places the results in the domains of the site. `SiteQuality.jsx` draws the screen with the cards of the
drawer.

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
