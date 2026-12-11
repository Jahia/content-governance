# Design decisions

One file per decision: what we decided, what content-governance v1 (`../content-governance`) does, and
why we changed it. A decision that is only partly settled says what is still open.

| # | Decision | Status |
|---|---|---|
| [001](001-prototype-first.md) | Build a prototype in four parts before the product | Accepted, revised: part 4 before part 3 |
| [002](002-target-platform.md) | Jahia 8.2.2, app-shell 4, jContent 3.8.2+, no compatibility with v1 | Accepted, revised |
| [003](003-the-rule-type-selects-its-inspector.md) | The rule type selects its inspector | Accepted, revised; no advice since 055 |
| [004](004-rules-live-in-the-system-site.md) | Rules, and the editorial frame, live in the system site only | Accepted, revised by 029: sites have rules too |
| [005](005-the-tree-is-the-layout.md) | The folder tree of the rules is the domain structure | Accepted, revised by 043 |
| [006](006-upgrades-only-add-rules.md) | An upgrade adds new rules and never changes existing ones | Principle accepted, details open |
| [007](007-issues-trace-back-to-content.md) | Issues trace back to a node, a property or a DOM element | Direction accepted, part 4; tier 2 settled by 048 |
| [008](008-content-editor-audits-draft-values.md) | Content Editor audits draft values through a server query | Accepted, revised |
| [009](009-foreign-issues-are-bound-to-an-audit.md) | Foreign issues are bound to a server-issued audit | Accepted, revised |
| [010](010-severity-never-blocks.md) | Two severities, `major` and `minor`, and none blocks publication | Accepted, revised |
| [011](011-measures-are-minor-issues.md) | Measures are issues, minor by default, not a separate kind | Accepted, revised |
| [012](012-naming.md) | `contentgovernance` and `contentgovernancemix`; Java stays `org.jahia.community` | Accepted |
| [013](013-issues-are-the-current-state.md) | Stored issues are the current state, not a history | Accepted, stored in the database |
| [014](014-front-end-stack.md) | The front-end stack: TypeScript, gql.tada, Vitest, CSS modules, Moonstone, Vite, dprint, oxlint | Accepted |
| [015](015-every-text-is-translated.md) | Every text a contributor reads is translated: Jahia rules, contributed rules and extensions | Principle accepted, messages implemented; no advice since 055 |
| [016](016-issues-are-relevant-until-their-inputs-change.md) | Stored issues are relevant until their content or their rules change; the site audit reuses them | Accepted, reading the last change open |
| [017](017-the-inspector-decides-the-scope.md) | One CND parent for every rule type; the inspector decides its scope: main resource or site | Accepted, revised |
| [018](018-a-rule-has-checks.md) | A rule has one or many checks, and each check holds its severity | Accepted, details open |
| [019](019-a-rule-type-is-a-node-type-and-an-inspector.md) | A rule type is a node type and an inspector that agree on names: checks, settings and reserved names | Accepted, two points open; no `advice` since 055 |
| [020](020-a-rule-that-cannot-run-keeps-its-issues.md) | A rule that cannot run keeps its issues, marked as possibly outdated | Accepted |
| [021](021-the-halves-of-an-audit-meet-in-the-store.md) | The server and foreign halves of a main resource audit run apart, dated by their start, and meet in the store | Accepted, cluster and access open; a replaced running audit expires since 045 |
| [022](022-the-api-rates-what-the-core-stored.md) | The core returns what it stored, and the GraphQL API rates it | Accepted |
| [023](023-regexp-rules-run-in-linear-time.md) | Regexp rules run on RE2/J in linear time, and their pattern is checked on save | Accepted, Content Editor display not verified |
| [024](024-the-sitemap-rule-asks-the-url-the-sitemap-module-publishes.md) | The sitemap rule asks for the URL that the sitemap module publishes | Accepted |
| [025](025-the-issue-store-is-a-set-of-tables-in-the-jahia-database.md) | The issue store is a set of tables in the database of Jahia, on the stack of content-versioning: embedded Hibernate, SQL patcher | Accepted, JCR comparison open; the table `running` revised by 045 |
| [026](026-the-site-view-reads-the-stored-site-audit.md) | The site view reads the stored site audit | Accepted |
| [027](027-the-first-ui-lists-the-issues-of-a-site.md) | The first UI lists the stored issues of a site in jContent, grouped by rule, then by check | Accepted, revised by 035 to 039 |
| [028](028-the-panel-audits-the-main-resource-in-jcontent.md) | The panel in jContent lists the issues of the main resource and audits it, the foreign rules in the browser | Accepted, revised by 035 to 039; by 054: the button shows only on a site where the module is enabled |
| [029](029-rules-live-in-the-content-folders-of-each-site.md) | Rules live in the content folders of the system site and of each site; a site rule applies to its site only | Accepted, domains revised by 043; a site where the module is off by 054 |
| [030](030-rule-types-group-checks-by-domain-and-runtime.md) | The v1 rules become the checks of 15 rule types, one per domain and runtime; the axe check `label` is `fieldLabel` | Accepted, rules left to port open; no advice, and the forbidden terms as two rules, since 055 |
| [031](031-rich-texts-are-read-on-the-server.md) | Rich texts are read on the server, found by their CND selector, with a small HTML parser | Accepted; drafts and page children settled by 041 and 042 |
| [032](032-checks-of-the-rendered-page-run-in-the-browser.md) | The checks of the rendered page run in the browser, one module per rule type, and the inspector validates their shape | Accepted, revised by 048 |
| [033](033-links-and-translations-read-the-repository.md) | Links and translations read the repository; external link requests are bounded and never reach a private address | Accepted |
| [034](034-geo-site-files-come-from-the-sitemap-root.md) | The GEO site files come from the root URL of the sitemap | Accepted |
| [035](035-issues-group-by-content-or-by-rule-major-first.md) | Issues group by content or by rule, with a switch, major issues first | Accepted, revised by 043: inside a domain tab; by 049: by node, By check; by 051: Show in the page; revised on 2026-12-11: the icon of the type of a node; counts as chips by 056 |
| [036](036-a-check-is-labelled-by-the-property-of-its-rule-type.md) | A check is labelled by the property of its rule type; a rule shows its label and its advice | Accepted, bundle of the rule types open; the label is `jcr:title` since 044; no advice since 055 |
| [037](037-the-browser-rates-a-main-resource-as-relevant-or-outdated.md) | The browser rates a main resource as relevant, outdated or not audited, from the dates of Jahia | Accepted, revised by 045: the state moves to the API |
| [038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md) | The panel docks beside the page, shows the state and the progress, and points to the content of each issue | Accepted, revised by 048; by 050: a box marks the element, the markup is short; by 051: Show in the page |
| [039](039-the-site-view-is-a-table-of-the-main-resources.md) | The site view is a table of the main resources, not a matrix of the checks | Accepted, revised by 046: the API pages, sorts and counts; by 049: two pages |
| [040](040-the-form-of-a-rule-reads-rule-settings-checks.md) | The form of a rule reads Rule, Settings, Checks, the axe checks by WCAG level, and every field has a label and a tooltip | Accepted; no `advice` field since 055 |
| [041](041-a-node-audit-reads-its-types-and-its-main-resource.md) | A node audit reads the types of its draft, and the saved content of a main resource, and returns the issues of its node | Accepted |
| [042](042-a-check-reads-the-fields-that-the-type-declares.md) | A check reads the fields that the type declares: thin content counts the titles, the title and description lengths run where the field exists | Accepted, the title of a type without `jcr:title` open |
| [043](043-domains-are-tabs-and-sections.md) | The domains under `contents/content-governance` are the tabs of the panel and of the site view, and their sub-folders the sections | Accepted, revised: four domains; counts revised by 046; tabs by 049; folder order in jContent open; counts as chips by 056; the forbidden terms as two rules by 055 |
| [044](044-rules-and-domains-take-their-title-from-jcr-title.md) | Rules and domain folders take their title from `jcr:title`; `label` is gone, rule types have short names, the French bundle is ASCII | Accepted; a title says what to do, and no advice, since 055 |
| [045](045-the-api-rates-and-the-browser-presents.md) | The API rates: the state of a main resource, the end of an audit, the labels and the defaults of the settings; the browser presents | Accepted, implemented; a replaced running audit expires, measured `LOST` on MariaDB on 2026-12-11; no advice since 055 |
| [046](046-the-api-pages-sorts-and-counts-the-main-resources.md) | The browser never loads a whole list: the API pages, sorts, filters and counts the main resources, per domain; the layout of the tabs stays in the browser | Accepted, implemented: counted in memory over grouped rows, measured to 5,000 main resources; business need open |
| [047](047-a-comment-says-what-the-code-cannot.md) | A comment says what the code cannot: no comment or docblock that restates the code | Accepted |
| [048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md) | A foreign issue runs on the preview and finds its node in the parsed edit frame, without its markers, by its selector or the one of a parent | Accepted, implemented: every issue of 4 pages matched, 70% on a node other than the main resource; Show in the page revised by 051; paths by 052; parent by 053, a parent with no twin open |
| [049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md) | By content groups by node with no tabs, By rule is By check, and the site view is two pages: Page overview and Site audit | Accepted, implemented; the head of a group sticks since 050; revised on 2026-12-11: the icon of the type of a node, the label of Expand all; counts as chips by 056 |
| [050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md) | The browser builds a short markup of the element of an issue, heading-order shows the heading before, a box marks the element, and the head of an open group sticks | Accepted, implemented; hidden element revised by 051; the carousel of Digitall home marks one logo since 053 |
| [051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md) | Show in the page shows only an element or a content in the page, and a hidden element marks its container with a note | Accepted, implemented: the caret of the collapsed menu of Digitall marks the header; a line of By check carries the buttons of its node |
| [052](052-an-audit-spares-the-exchanges-with-the-server.md) | An audit spares the exchanges with the server: the paths of its markers resolve in one request | Accepted, implemented: one query of aliased `nodeByPath`, 6 GraphQL operations of the panel on the Luxe blog instead of 16; three exchanges to spare open |
| [053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md) | When its selector misses, a foreign issue finds the twin of its element, same tag, attributes and text, in the nearest parent that holds one | Accepted, implemented: 22 issues of 5 pages moved to their own node, the logos of the carousel of Digitall home among them; a parent with no twin open |
| [054](054-a-site-where-the-module-is-disabled-shows-none-of-its-entries.md) | A site where the module is disabled shows none of its entries: the header button, the menu entry and its pages; the API still accepts audits and queries for it | Accepted, implemented: the routes through jContent's `requireModuleInstalledOnSite`, the button through the query it already sends; the API on a disabled site not measured; a deploy keeps a disabled site since 2026-12-11 |
| [055](055-the-title-of-a-rule-says-what-to-do.md) | The title of a rule says what to do, and a rule has no advice | Accepted, implemented: no `advice` in the CND, the form, the API or the UI; 17 rules seeded with titles of that form, the forbidden terms as two rules |
| [056](056-counts-are-standard-chips-in-their-own-columns.md) | Counts are standard chips: two in a tab, and at the right of a row in a column for each severity | Accepted, not implemented |

The [glossary](glossary.md) defines the words of the design and the words to avoid.

[Future ideas](future-ideas.md) lists what came up and the prototype leaves out.
