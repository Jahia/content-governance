# Design decisions

One file per decision: what we decided, what content-governance v1 (`../content-governance`) does, and
why we changed it. A decision that is only partly settled says what is still open.

| # | Decision | Status |
|---|---|---|
| [001](001-prototype-first.md) | Build a prototype in four parts before the product | Accepted |
| [002](002-target-platform.md) | Jahia 8.2.2, app-shell 4, jContent 3.8.2+, no compatibility with v1 | Accepted, revised |
| [003](003-rule-node-type-is-its-runner.md) | The node type of a rule selects its runner | Accepted |
| [004](004-rules-live-in-the-system-site.md) | Rules, and the editorial frame, live in the system site only | Accepted, may be revisited |
| [005](005-the-tree-is-the-layout.md) | The folder tree of the rules is the domain structure | Accepted |
| [006](006-upgrades-only-add-rules.md) | An upgrade adds new rules and never changes existing ones | Principle accepted, details open |
| [007](007-findings-trace-back-to-content.md) | Findings trace back to a node, a property or a DOM element | Direction accepted, part 4 |
| [008](008-live-checks-run-on-the-server.md) | Content Editor checks unsaved values through a server query | Accepted |
| [009](009-browser-results-are-bound-to-a-run.md) | Browser results are bound to a server-issued run | Accepted |
| [010](010-severity-never-blocks.md) | Two levels, `critical` and `suggestion`, and none blocks publication | Accepted |
| [011](011-measures-are-low-level-issues.md) | Measures are low-level issues, not a separate kind | Accepted |
| [012](012-naming.md) | `contentgovernance` and `contentgovernancemix`; Java stays `org.jahia.community` | Accepted |
| [013](013-results-are-the-current-state.md) | Stored results are the current state, not a history | Accepted, storage open |
| [014](014-front-end-stack.md) | The front-end stack: TypeScript, gql.tada, Vitest, CSS modules, Moonstone, Vite, dprint, oxlint | Accepted |

[Future ideas](future-ideas.md) lists what came up and the prototype leaves out.
