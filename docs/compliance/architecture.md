# How the Compliance section works

The Compliance section is one of the three sections of the Content Governance bundle. Its parts: the
rules of the subdomains `terms`, `glossary` and `writing`, a Java service that scans, GraphQL
fields that expose it, a
per-site switch checked on the server, and two React 18 entry points of the module's UI extension
(the **Compliance** section of the drawer and the jContent dashboard).

```
Drawer, Compliance section ──► complianceScan.scanPage ─┐
                                                        ├─► SiteFeatures gate ─► ComplianceScanService ─► JCR (caller's session, default workspace)
jContent dashboard         ──► complianceScan.scanSite ─┘                               │
                                                                                         ├─► ComplianceRules: the rules of Compliance of ContentRules (system session)
                                                                                         └─► CheckRegistry: each value, as frame.check runs a text
```

## Code

Java, under `org.jahia.community.contentgovernance.compliance`:

| Package | Holds |
|---|---|
| `model` (exported) | Records of the reports: `ComplianceReport`, `SiteComplianceReport`, `ComplianceIssue`, `LocationReport`, `TermUsage`, `Glossary` (a folder of rules applied), enums |
| `service.spi` (exported) | `ComplianceScanService`: `scan(page, uiLocale, renderedPaths)` and `scanSite(site, uiLocale)` |
| `choicelist` | `SiteLanguagesInitializer`: `choicelist[complianceSiteLanguages]`, every language of the site (Jahia's `siteLanguage` offers the live-active ones only) |
| `service.internal` | `ComplianceScanServiceImpl` (tree walk), `ComplianceRules` (the rules that apply), `ValueFindings` (the findings of the registry on one value), `PlacedFinding` (one finding with its place, term and replacement), `Excerpt`, `GlossarySeeder` (a JCR listener on `j:installedModules`: when a site enables the module and has no folder `contents/compliance-glossaries`, creates it with a folder for the default language and one example rule from the resource bundle, once per site: flag `glossarySeeded` on the settings node. The titles of the two folders take each language of the bundle, and the module adds the missing ones when it starts) |
| `graphql` | `GqlComplianceScan` (`scanPage`, `scanSite`) and the `Gql*` views; schema names are prefixed (`ComplianceIssue`, `ComplianceScanStatus`...) |

Shared with the other sections:

| Package or folder | Holds |
|---|---|
| `org.jahia.community.contentgovernance.graphql` | `ContentGovernanceQueryExtension`, which adds `complianceScan` and `contentGovernance` to the root `Query`, and the bundle's `DXGraphQLExtensionsProvider` |
| `org.jahia.community.contentgovernance.text` | `PlainText` (rich text to text), which the pattern engine reads too, `FoldedText` and `TermPattern` |
| `org.jahia.community.contentgovernance.check` | `CheckRegistry`, which runs the rules of each check type: the pattern rules on `PatternEngine`, the AI rules on the AI engine of a module, and the code rules on the checks of every module |
| `org.jahia.community.contentgovernance.settings` | `Features` (section and tab ids: the Compliance section is `compliance`, with no tabs) and `SiteFeatures` (the server-side gate) |
| `src/javascript/drawer/` | `GovernanceAction` draws a header button per panel. `GovernanceDrawer` holds the panels. `GovernancePanel` shows the domains of the layout and the tabs of other modules, and `DomainTab` the sections of a domain. |
| `src/javascript/compliance/` | `useComplianceScan.js`, `ComplianceParts.jsx` and `complianceState.js` (the scan in the drawer), `scan.gql.js`, `renderedPaths.js` (frame paths), `dashboard/` (dashboard, `scanSite.gql.js`, CSV and JSON exports) |
| `src/javascript/common/SectionGate.jsx` | Shows the dashboard only while the site keeps the section on |

## Content types

A term is a `ccs:contentRule` of the check type `PATTERN`, which
[`../content-rules/catalog.md`](../content-rules/catalog.md) describes. A list of terms is a content
folder of rules, with the permissions of that folder.

Since [content-governance#154](https://github.com/Jahia/content-governance/issues/154), the scan
applies each rule of the domain `compliance` that the check registry runs on a value. A rule belongs to
the domain through its subdomain, as the site places it: `terms`, `glossary`, `writing`, and
a subdomain that an administrator adds under Compliance. The subdomain `readability` is the exception:
its rules measure a whole page, and the Readability tab of the page shows them. Two kinds of rules
qualify:

- A pattern rule that the site keeps on, that applies on the day, and that is not a
  mandatory mention. A rule of another language stays, because a glossary rule reports a form of its
  term in any language.
- A rule whose check another module registers for the scope `VALUE`, such as `acme.erpPrice` of the
  test module. Its findings show like the findings of a term.

A pattern rule of another domain, such as one of the subdomain `seo`, shows in its own tab, not in
Compliance. An AI rule
runs on a whole page only, so the scan never calls a model.

`ccs:glossary` and `ccs:glossaryTerm` stay declared in `src/main/resources/META-INF/definitions.cnd`,
hidden from the create menu, until no site holds one. `LegacyTerms` converts each of their nodes when
the module starts: [`glossary-guide.md`](glossary-guide.md#on-an-instance-that-held-glossaries) gives
the mapping. A `ccs:glossary` also accepts `ccs:contentRule` children, because Jackrabbit checks the
new type of a child against the child definitions of its parent: the terms convert first, then the
glossary becomes a content folder.

## Where the scans are started

**Drawer.** `GovernanceAction` (header action `headerPrimaryActions`) shows the **Content governance**
button on a `jnt:page` or a `jmix:mainResource` of a site that enables the module. The settings of
the site (`contentGovernance.siteSettings`) must keep the governance panel on. The layout of the site
gives the domains and their subdomains.

The scan runs once for the drawer. It starts the first time the drawer shows the subdomain `terms`
or `glossary`. It also starts for a domain where the site places a term rule in another subdomain. A
term shows in the subdomain of its rule, or in `terms` for a rule with none.

On a node that is not a `jnt:page`, or for a user who lacks `jcr:write` on it (`useNodeChecks`), the
scan does not run. Its sections then say why (`drawer.unavailable.notPage`,
`drawer.unavailable.noWrite`). **Edit** closes the drawer and opens Content Editor with an
`onClosedCallback` that reopens the drawer on the subdomain, which scans again.

**Dashboard.** An `adminRoute` on `jcontent-contentGovernanceGroup:30` (the **Content governance** group of jContent's **Additional** accordion), with
`requiredPermission: 'jContentAccess'` and `requireModuleInstalledOnSite`. `SectionGate` reads the
site's settings and shows "Switched off for this site" instead of the dashboard when `compliance` is
off: the route is registered once for every site, so the entry stays listed. The dashboard remounts
on a site or language switch and runs `scanSite`.

## What a scan reads

Both scans read the **default** workspace in one content language, with the session of the user who
asks. Nothing is written.

**Text properties.** A `STRING` property whose editor is text, text area or rich text, with no value
constraint (choice lists and tokens are technical values) and not hidden. `jcr:title` and
`jcr:description` are read; every other property of the `jcr`, `j`, `jmix`, `jnt`, `mix`, `nt` and
`rep` namespaces is not. Rich text goes through `PlainText.fromHtml`: scripts, styles and comments
dropped, block tags turned into spaces, inline tags removed (so `<b>gra</b>tuit` stays one word),
entities decoded. The scan gives each value to the checks as HTML. A rich text goes as it is, and
another text goes escaped (`PlainText.toHtml`), so the pattern engine reads the same text as the
scan. System children (`j:translation_*`, `j:acl`, vanity URLs) and the rule nodes
themselves are skipped.

**Page scan** (`scanPage`), what the page shows:

| Origin | Read |
|---|---|
| `PAGE` | The page and every node under it, sub-pages excluded |
| `REFERENCE` | The target of each `jmix:nodeReference` (`j:node`) met on the way, with its tree |
| `SHARED` | The `jmix:list` children (areas) of each ancestor page up to home for which the page has no child of the same name: the header and footer on home |
| `SHARED` | The `renderedPaths` the Compliance section collected from the Page Builder frame (`iframe[data-sel-role="page-builder-frame-active"]`, when its `[jahiatype="mainmodule"]` is the scanned page; `[jahiatype="module"][path]`): listing items, chrome editable on home. Only paths in the page's site, outside the page's tree and not its ancestors, at most 2,000 |

Without that frame (the drawer opened from jContent rather than Page Builder), `renderedPaths` is
empty and the section shows the **Listings not included** banner.

Locked chrome (a `readOnly` absolute area shown on a page other than its owner) renders in the edit
frame without any `jahiatype` marker, so the frame cannot name it; that is why the ancestor areas
are read on the server.

**Site scan** (`scanSite`), where content is stored: every `jnt:page` of the site with its own tree,
then every content item (each non-folder child of the `contents` folders) with its tree. References
are not followed and ancestor areas are not added, so each node counts once. Locations with issues
come pages first in path order, then content items; rules are ranked by uses.

## Matching

The scan runs each value through `CheckRegistry.runRules`, with the rules of Compliance.
`frame.check` runs a text through `CheckRegistry.run`, so both give the same findings for the same
text.

An issue takes four things from its finding: the matched text, its place (`start` and `end`), the
term and the replacement. It takes the id, the severity, the advice and the folder from its rule. A
check that gives no place, such as `acme.erpPrice`, gets the first place of its text in the value.
Its term is the label of its rule, such as "Prices from the ERP". One rule gives 50 findings or fewer
on one value, and the report sets `truncated` when a rule reaches that number.

The pattern engine (`PatternEngine`) applies all the pattern rules of one value
together, with `RuleChecker.Finder`. It compiles the finder once for a set of rules, so the texts of
one scan share it. A
rule of the match mode `term` goes through `TermPattern` (package `text`), and a regular expression
reads the text as it is written, in any case, unless an inline flag such as `(?-i)` turns the case
on. `TermPattern` folds both the term and the text the same way (`FoldedText`): lower case, NFD
with combining marks removed, typographic apostrophes to `'`, `œ`/`æ`/`ß` to `oe`/`ae`/`ss`. It keeps
an offset map, so a match is reported on the original text, combining marks after the last letter
included. Each form of a term becomes one regular expression (quoted, Unicode classes), the longest
form first:

| Term | Pattern around the term |
|---|---|
| `best` | no word character before, none after |
| `guarant*` | no word character before, any word characters after |
| `*free` | nothing before, no word character after |
| `*free*` | nothing before, any word characters after |

A word character is a letter or digit of a script that separates words with spaces: Han, Hiragana,
Katakana, Thai, Lao, Khmer and Myanmar letters are not, so a whole-word term matches inside a
Japanese or Chinese sentence and a prefix stops at the end of the term there. As with `\b`, the
check before (after) the term applies only when the term's first (last) character is a word
character: 情報 is found in ユーザー情報, where ー is a Common-script letter. Folding leaves kana and
Han as written but composed (removing combining marks would turn ガ into カ; カ + U+3099 is composed
into ガ, U+F900 into U+8C48) and turns fullwidth ASCII into plain ASCII.

White space inside a term matches any run of white space. Each rule reports its own matches, so two
rules with the same term each give a finding, with the advice of each rule. A term match that lies
inside a longer term match of another rule reports nothing there: with the rules "Baggins" and
"Sackville-Baggins", the text "Sackville-Baggins" gives one finding. A regular expression neither
hides a term nor is hidden by one. A match inside a form of
the replacement of the rule is the right term: the replacement is searched in any case, with its
accents.

`PlainText.fromHtml` strips tags in one forward pass (every search starts where the previous one
ended; an unclosed comment or script drops the rest of the value), so a hostile value stays
linear: the regular expressions it replaces took 23 s on 160 KB of `<`. A `<` that no `>` follows is
text, with the rest of the value: `Prices < 10 EUR` stays as it is. `Excerpt` keeps about 60
characters on each side, cut at spaces.

## API

`complianceScan` is a root `Query` field, as it was in Content Compliance Scan; the module's own
settings live under `contentGovernance`.

```graphql
query {
  complianceScan {
    scanPage(path: "/sites/mySite/home/about", language: "en", uiLanguage: "en", renderedPaths: []) {
      pagePath language status scannedContents truncated
      glossaries { path uuid title termCount }
      issues { nodePath nodeUuid nodeName nodeType propertyName propertyLabel ruleId severity folder
               term matchedText before after reason alternative glossaryPath origin originPath }
    }
    scanSite(siteKey: "mySite", language: "en", uiLanguage: "en") {
      siteKey language status scannedPages scannedContents skippedLocations truncated
      glossaries { path uuid title termCount }
      terms { ruleId term folder reason alternative uses locations }
      locations { path uuid name kind typeLabel issueCount issues { nodePath propertyLabel ruleId folder term matchedText before after reason } }
    }
  }
}
```

`status` is `SAFE`, `ISSUES` or `NO_GLOSSARY` (no rule of Compliance for the language). `term` is the
term that the finding names. It is the pattern of the rule, a form of a glossary term of another
language, or the label of a rule of another check. `reason` is the advice of the rule, `alternative` the
replacement, and `glossaryPath` the same value as
`folder`, kept for the clients of version 1. `uiLanguage`
sets the language of the type and field labels (English by default). Report text is plain text;
clients escape it.

Whether the section is on for a site:

```graphql
query { contentGovernance { siteSettings(siteKey: "mySite") { sections { id enabled } } } }
```

A site administrator switches the domain `compliance` off in **jContent > Additional > Content governance > Rules & domains** (`site-admin` on the
site), which writes the `off` list of the layout of the site:
[`../content-rules/catalog.md`](../content-rules/catalog.md#the-layout-of-a-site). A site with no
layout has the domain on.

## Permissions and checks

All checks run on the server; the button, the tab and the dashboard entry only decide what is drawn.

| Field | Refused when |
|---|---|
| `scanPage` | guest; invalid language; the path is missing, unreadable or not a `jnt:page`; the caller lacks `jcr:write` on the page; the site does not enable the module or switched the Compliance section off; more than 5 `scanPage` in one request |
| `scanSite` | guest; invalid language or site key; the site is missing or unreadable; the caller lacks `jContentAccess` on the site; the site does not enable the module or switched the Compliance section off; more than 1 `scanSite` in one request |

The site check is `SiteFeatures.isEnabled(<site path>, "compliance")`: the module enabled on the
site directly or through a module the site enables (`getInstalledModulesWithAllDependencies`, as
jContent checks it), and `compliance` not in the site's switched-off ids. A refusal answers "The
compliance scan is not enabled on this site". The per-request caps stop one request from running a
scan many times through aliases.

`SiteFeatures` reads the site's switches with a system session, because the same gate serves
scheduled jobs of the GEO section that have no caller; it reads only that settings node. The scans
read the content with the session of the caller: what the caller cannot read is not scanned. The
rules are read with a system session (`ContentRules`), so a rule of a folder that the caller cannot
read still applies. Both are read-only queries, so the CSRF guard has nothing to decide.

## Limits

| Scan | Contents read | Issues listed |
|---|---|---|
| Page | 5,000 | 1,000 |
| Site | 20,000 | 5,000 |

Past a limit the report sets `truncated` and the UI says so. A page or content item that cannot be
read (a `RepositoryException`: a type definition gone, a provider down) is skipped and counted in
`skippedLocations`; in a page scan, a rendered path or ancestor that cannot be read is skipped.
Rendered paths taken from the frame: 2,000. On a site of 86 pages and 2,272 contents the site scan
takes about a second.

## Migration from Content Compliance Scan

Content Governance declares the same `ccs:` and `ccsmix:` types as Content Compliance Scan 1.0.1 and
the same root GraphQL field (`complianceScan`), and its scan code is the old module's, moved from
`org.jahia.community.compliancescan` to `org.jahia.community.contentgovernance.compliance`. The only
behaviour change on the server is the gate: the old module checked that the site enables
`content-compliance-scan`; this one checks `content-governance` and the site's Compliance switch.

The old module must be uninstalled before Content Governance is installed: both declare the same
types and the same GraphQL field.

**The types change owner when the module starts.** Jahia registers a node type under the module
that declared it first (its `systemId`), and keeps it there after that module is uninstalled while
content uses it. On an instance that had Content Compliance Scan, the `ccs:` types therefore stay
registered under `content-compliance-scan`, and the definitions in Content Governance's CND are
ignored (the log says "already defined with a different systemId"). Jahia looks up a type's labels,
tooltips and icon in the module the type is registered under, and jContent offers a type in **New
content** only when that module is enabled on the site; that module is gone, so with 1.0.0 the types
were missing from **New content** and showed their technical names. The content itself is untouched
and the scan matches types by name, so scans kept finding what they found before.

From 1.1.0, `GlossaryTypeOwner` runs when the module starts. When the glossary type is registered to
`content-compliance-scan` and that module is not installed, it unregisters that module's types from
the registry, registers this bundle's CND under `content-governance`, and, on the processing server
only, writes the new definitions (`JCRStoreService.deployDefinitions`) and then drops the old
module's stored ones (`undeployDefinitions`, which by then unregisters no type in the repository).
Every node of a cluster moves the types in its own registry. Same definitions, so existing nodes stay
valid; checked on a local Jahia 8.2.3.2 through a full restart. What authors see: [`glossary-guide.md`](glossary-guide.md#on-an-instance-that-had-content-compliance-scan).

## Known gaps

- Not read: images (`alt` texts in rich text, image titles), choice-list labels, tags and categories,
  files and their metadata.
- A page scan can list an ancestor's area that the page's template does not display (an area name
  used only on the home page template).
- The site scan does not follow content references to other sites.
- Matching edge cases not handled: halfwidth katakana (ｶﾞｲﾄﾞ is not ガイド), Thai tone marks
  (stripped with other combining marks, so ไม่ also finds ไม), Greek final ς (not folded to σ), and a
  supplementary-plane letter right before a term is not seen by the boundary check.
- The rule type shows in Page Builder's add-content menu (content folders accept only
  `jmix:droppableContent`); a rule on a page applies too.
- A translator with `jcr:modifyProperties_<lang>` but no `jcr:write` on the page cannot run the page
  scan: the Compliance tab is greyed out for them.
- The drawer's Compliance section reads pages only: on a main resource (an article on its own URL)
  the tab is greyed out. The site dashboard covers content items.
- The drawer opened from jContent (not Page Builder) has no frame, so listing items are not read;
  the section says so.
- Labels and icons of the glossary types on an instance migrated from Content Compliance Scan (above).
- Publication is not blocked: [`publication-blocking.md`](publication-blocking.md).
- The unit tests and the Cypress suite of the module cover the section.
