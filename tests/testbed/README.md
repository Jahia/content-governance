# The testbed: Digitall and Luxe, with known results

What Content Governance answers on the two demo sites of Jahia, recorded in `known-results/` and compared on
every later run. The unit tests and the Cypress suite check what the module does on content they build for
it; the testbed checks it on content nobody wrote for it: real templates, real pages in several languages,
real defects. A change that changes no feature, such as a refactor, leaves every known result the same.

## Run it

On a Jahia set up for the Cypress suite (`../local.run.sh`, README of the repository, "Build"), which deploys
the module and the jContent and engine it needs:

```bash
node testbed.mjs setup     # imports Digitall and Luxe, enables the module, adds terms (a few minutes, once)
node testbed.mjs verify    # compares with known-results/, exit 1 and the first differences on a change
```

`node testbed.mjs record` writes the known results again: run it when a change of the results is intended,
and commit the files with the change, so that its review shows what editors will see differently.
`--only <prefix>` limits a run to the files whose name starts with it (`pages/luxe`, `geo`, `compliance`).
`node testbed.mjs reset` deletes both sites, for a fresh `setup`. `JAHIA_URL` and `SUPER_USER_PASSWORD`
(or `--url` and `--password`) name another Jahia.

## What it records

| Files | What | Through |
|---|---|---|
| `rules/<site>-<language>` | The domains and the rules of the site, as Rules & domains shows them | GraphQL `contentDomains`, `contentRules` |
| `pages/<site>/<language>/<page>` | The check of the server on every page in every language: each rule, its values and its findings | GraphQL `checkPage`, the drawer's Page quality |
| `compliance/<site>-<language>` | The compliance scan of the site | GraphQL `complianceScan.scanSite`, the Compliance dashboard |
| `site-rules/<site>` | The rules that run once per site | GraphQL `runSiteRules`, the Site quality screen |
| `geo/<site>-<language>-<action>` | The reads of GEO readiness: sitemap, languages, schema, guest visibility | The servlet `geo/site-scan`, with a browser session and the token of the CSRF guard, as the dashboard calls it |

It leaves out the GEO site scan (`runScan`), which fetches every published page over HTTP. The checks that run
in the editor's browser are recorded apart, on request (below).

The sites: Digitall 3.0.0 (English, French, German) and Luxe 1.1.0 (English, French), at the versions of
`provisioning-testbed.yml`. `setup` adds a folder of term rules to each site, superlatives that their text
uses (`leading`, `unique`, `exclusive`...), so that the compliance scan finds something. It then shows each
page once in edit mode: Page Builder writes the areas that a page lacks the first time it shows it, unpublished
content that the check of Jahia health reports, so they exist before a result is recorded.

## The checks of the browser

axe-core and ecodesign run in the drawer, in the editor's browser. `../cypress/testbed/drawer.testbed.ts` opens
the drawer on every page of both sites in English, as an editor does, and the drawer stores each audit; the
option `--drawer` then records or compares them in `drawer/<site>/en/<page>` (about 3 minutes):

```bash
cd .. && SKIP_DEPLOY=1 ./local.run.sh --config specPattern='cypress/testbed/**/*.testbed.ts' --spec cypress/testbed/drawer.testbed.ts
cd testbed && node testbed.mjs verify --drawer
```

The nightly suite leaves this spec out (its `specPattern`). It keeps what two audits of the same page give
the same: the results of axe-core, with no inline style in the HTML they quote (a script animates the
parallax of Digitall), and the criteria of ecodesign that read the markup (size of the markup, dimensions of
the images, autoplay). The Web Vitals and the criteria that count what the browser loaded (weight, requests,
fonts, image formats and sizes, third parties, lazy loading) change with its cache and its timing.

## What it ignores

Each result is normalised, so that two runs on the same module give the same files:

- the time of a run (a key that ends in `At` and holds a time, `durationMs`...) reads `<volatile>`;
- the identifier of a node, in a text too, reads `node:<its path>`: an import of Luxe gives its nodes new
  identifiers, and the module writes its example glossary on each setup. One cut by the server reads `<uuid>…`;
- the place of an element among its siblings in a selector (`:nth-child(n)`), and the order of a list of
  objects: some lists follow a query of the repository, whose order an import does not keep. The order that
  the drawer shows is its own, and the Cypress suite checks it.

The GEO reads `sitemap` and `guestVisibility` are rate limited (30 calls of a user in 10 minutes) and a run
makes 10: a run waits a refusal out rather than record it.
