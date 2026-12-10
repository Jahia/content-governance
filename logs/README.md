# Design decisions

One file per decision: what we decided, what content-governance v1 (`../content-governance`) does, and
why we changed it. A decision that is only partly settled says what is still open.

| # | Decision | Status |
|---|---|---|
| [001](001-prototype-first.md) | Build a prototype in four parts before the product | Accepted |
| [002](002-target-platform.md) | Jahia 8.2.2, app-shell 4, jContent 3.8.2+, no compatibility with v1 | Accepted, revised |
| [003](003-the-rule-type-selects-its-inspector.md) | The rule type selects its inspector | Accepted, revised |
| [004](004-rules-live-in-the-system-site.md) | Rules, and the editorial frame, live in the system site only | Accepted, may be revisited |
| [005](005-the-tree-is-the-layout.md) | The folder tree of the rules is the domain structure | Accepted |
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
| [027](027-the-first-ui-lists-the-issues-of-a-site.md) | The first UI lists the stored issues of a site in jContent, grouped by rule, then by check | Accepted |
| [028](028-the-panel-audits-the-main-resource-in-jcontent.md) | The panel in jContent lists the issues of the main resource and audits it, the foreign rules in the browser | Accepted |

The [glossary](glossary.md) defines the words of the design and the words to avoid.

[Future ideas](future-ideas.md) lists what came up and the prototype leaves out.
