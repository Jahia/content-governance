# Design decisions

One file per decision: what we decided, what content-governance v1 (`../content-governance`) does, and
why we changed it. A decision that is only partly settled says what is still open.

| # | Decision | Status |
|---|---|---|
| [001](001-prototype-first.md) | Build a prototype in four parts before the product | Accepted |
| [002](002-target-platform.md) | Jahia 8.2.2, app-shell 4, jContent 3.8.2+, no compatibility with v1 | Accepted, revised |
| [003](003-the-rule-type-selects-its-inspector.md) | The rule type selects its inspector | Accepted, revised |
| [004](004-rules-live-in-the-system-site.md) | Rules, and the editorial frame, live in the system site only | Accepted, revised by 029: sites have rules too |
| [005](005-the-tree-is-the-layout.md) | The folder tree of the rules is the domain structure | Accepted, revised by 043 |
| [006](006-upgrades-only-add-rules.md) | An upgrade adds new rules and never changes existing ones | Principle accepted, details open |
| [007](007-issues-trace-back-to-content.md) | Issues trace back to a node, a property or a DOM element | Direction accepted, part 4 |
| [008](008-content-editor-audits-draft-values.md) | Content Editor audits draft values through a server query | Accepted, revised |
| [009](009-foreign-issues-are-bound-to-an-audit.md) | Foreign issues are bound to a server-issued audit | Accepted, revised |
| [010](010-severity-never-blocks.md) | Two severities, `major` and `minor`, and none blocks publication | Accepted, revised |
| [011](011-measures-are-minor-issues.md) | Measures are issues, minor by default, not a separate kind | Accepted, revised |
| [012](012-naming.md) | `contentgovernance` and `contentgovernancemix`; Java stays `org.jahia.community` | Accepted |
| [013](013-issues-are-the-current-state.md) | Stored issues are the current state, not a history | Accepted, stored in the database |
| [014](014-front-end-stack.md) | The front-end stack: TypeScript, gql.tada, Vitest, CSS modules, Moonstone, Vite, dprint, oxlint | Accepted |
| [015](015-every-text-is-translated.md) | Every text a contributor reads is translated: Jahia rules, contributed rules and extensions | Principle accepted, messages implemented |
| [016](016-issues-are-relevant-until-their-inputs-change.md) | Stored issues are relevant until their content or their rules change; the site audit reuses them | Accepted, reading the last change open |
| [017](017-the-inspector-decides-the-scope.md) | One CND parent for every rule type; the inspector decides its scope: main resource or site | Accepted, revised |
| [018](018-a-rule-has-checks.md) | A rule has one or many checks, and each check holds its severity | Accepted, details open |
| [019](019-a-rule-type-is-a-node-type-and-an-inspector.md) | A rule type is a node type and an inspector that agree on names: checks, settings and reserved names | Accepted, two points open |
| [020](020-a-rule-that-cannot-run-keeps-its-issues.md) | A rule that cannot run keeps its issues, marked as possibly outdated | Accepted |
| [021](021-the-halves-of-an-audit-meet-in-the-store.md) | The server and foreign halves of a main resource audit run apart, dated by their start, and meet in the store | Accepted, cluster and access open |
| [022](022-the-api-rates-what-the-core-stored.md) | The core returns what it stored, and the GraphQL API rates it | Accepted |
| [023](023-regexp-rules-run-in-linear-time.md) | Regexp rules run on RE2/J in linear time, and their pattern is checked on save | Accepted, Content Editor display not verified |
| [024](024-the-sitemap-rule-asks-the-url-the-sitemap-module-publishes.md) | The sitemap rule asks for the URL that the sitemap module publishes | Accepted |
| [025](025-the-issue-store-is-a-set-of-tables-in-the-jahia-database.md) | The issue store is a set of tables in the database of Jahia, on the stack of content-versioning: embedded Hibernate, SQL patcher | Accepted, JCR comparison open |
| [026](026-the-site-view-reads-the-stored-site-audit.md) | The site view reads the stored site audit | Accepted |
| [027](027-the-first-ui-lists-the-issues-of-a-site.md) | The first UI lists the stored issues of a site in jContent, grouped by rule, then by check | Accepted, revised by 035 to 039 |
| [028](028-the-panel-audits-the-main-resource-in-jcontent.md) | The panel in jContent lists the issues of the main resource and audits it, the foreign rules in the browser | Accepted, revised by 035 to 039 |
| [029](029-rules-live-in-the-content-folders-of-each-site.md) | Rules live in the content folders of the system site and of each site; a site rule applies to its site only | Accepted, domains revised by 043 |
| [030](030-rule-types-group-checks-by-domain-and-runtime.md) | The v1 rules become the checks of 15 rule types, one per domain and runtime; the axe check `label` is `fieldLabel` | Accepted, rules left to port open |
| [031](031-rich-texts-are-read-on-the-server.md) | Rich texts are read on the server, found by their CND selector, with a small HTML parser | Accepted; drafts and page children settled by 041 and 042 |
| [032](032-checks-of-the-rendered-page-run-in-the-browser.md) | The checks of the rendered page run in the browser, one module per rule type, and the inspector validates their shape | Accepted |
| [033](033-links-and-translations-read-the-repository.md) | Links and translations read the repository; external link requests are bounded and never reach a private address | Accepted |
| [034](034-geo-site-files-come-from-the-sitemap-root.md) | The GEO site files come from the root URL of the sitemap | Accepted |
| [035](035-issues-group-by-content-or-by-rule-major-first.md) | Issues group by content or by rule, with a switch, major issues first | Accepted, revised by 043: inside a domain tab |
| [036](036-a-check-is-labelled-by-the-property-of-its-rule-type.md) | A check is labelled by the property of its rule type; a rule shows its label and its advice | Accepted, bundle of the rule types open; the label is `jcr:title` since 044 |
| [037](037-the-browser-rates-a-main-resource-as-relevant-or-outdated.md) | The browser rates a main resource as relevant, outdated or not audited, from the dates of Jahia | Accepted, revised by 045: the state moves to the API |
| [038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md) | The panel docks beside the page, shows the state and the progress, and points to the content of each issue | Accepted |
| [039](039-the-site-view-is-a-table-of-the-main-resources.md) | The site view is a table of the main resources, not a matrix of the checks | Accepted, revised by 046: the API pages, sorts and counts |
| [040](040-the-form-of-a-rule-reads-rule-settings-checks.md) | The form of a rule reads Rule, Settings, Checks, the axe checks by WCAG level, and every field has a label and a tooltip | Accepted |
| [041](041-a-node-audit-reads-its-types-and-its-main-resource.md) | A node audit reads the types of its draft, and the saved content of a main resource, and returns the issues of its node | Accepted |
| [042](042-a-check-reads-the-fields-that-the-type-declares.md) | A check reads the fields that the type declares: thin content counts the titles, the title and description lengths run where the field exists | Accepted, the title of a type without `jcr:title` open |
| [043](043-domains-are-tabs-and-sections.md) | The domains under `contents/content-governance` are the tabs of the panel and of the site view, and their sub-folders the sections | Accepted, revised: four domains; counts revised by 046; folder order in jContent open |
| [044](044-rules-and-domains-take-their-title-from-jcr-title.md) | Rules and domain folders take their title from `jcr:title`; `label` is gone, rule types have short names, the French bundle is ASCII | Accepted |
| [045](045-the-api-rates-and-the-browser-presents.md) | The API rates: the state of a main resource, the end of an audit, the labels and the defaults of the settings; the browser presents | Accepted, implemented |
| [046](046-the-api-pages-sorts-and-counts-the-main-resources.md) | The browser never loads a whole list: the API pages, sorts, filters and counts the main resources, per domain; the layout of the tabs stays in the browser | Accepted, not implemented; business need open |
| [047](047-a-comment-says-what-the-code-cannot.md) | A comment says what the code cannot: no comment or docblock that restates the code | Accepted |

The [glossary](glossary.md) defines the words of the design and the words to avoid.

[Future ideas](future-ideas.md) lists what came up and the prototype leaves out.
