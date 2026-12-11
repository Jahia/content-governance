# 017 — The inspector decides the scope of a rule type

**Status:** accepted (2026-12-08), revised (2026-12-09): two scopes instead of three

## Decision

The scope of a rule is the audit that runs it and stores its issues. There are two scopes:

- **Main resource**: the rule inspects a main resource, a page or a node of a type that extends
  `jmix:mainResource`, such as a news item. Its issues are stored under the main resource and show in its
  row of the site view.
- **Site**: the rule inspects what belongs to the whole site, such as its sitemap or its `robots.txt`. Its
  issues are stored under the site node.

Where a rule runs is a separate question, which the kind of its inspector answers: a server inspector reads
the nodes on the server, and a foreign inspector validates what the browser or a third party reports
([009](009-foreign-issues-are-bound-to-an-audit.md)). The two questions combine freely:

| Scope         | Server inspector                                       | Foreign inspector                |
| ------------- | ------------------------------------------------------ | -------------------------------- |
| Main resource | A regexp on a text, the length of the meta description | axe-core, the weight of the page |
| Site          | A valid sitemap                                        | Not wired yet: no rule needs it  |

Three entry points run the rules of a scope:

- **Content Editor** runs the server rules of main resources on the draft values of one node, and stores
  nothing ([008](008-content-editor-audits-draft-values.md)).
- **The panel** audits the main resource it is open on: the server rules run on the main resource and its
  content, and a foreign audit opens for the foreign rules. A row of the site view starts the same audit.
- **The site view** runs the site rules, and shows the stored issues of every main resource
  ([016](016-issues-are-relevant-until-their-inputs-change.md)). It runs no main resource audit.

Every rule type extends one abstract node type, `contentgovernance:rule`, and nothing else. The three mixins
`contentgovernancemix:contentRule`, `pageRule` and `siteRule` are removed. The inspector that handles a rule
type ([003](003-the-rule-type-selects-its-inspector.md)) declares its scope in code: `Inspector.scope()`. A rule
type has one scope. A rule whose type has no inspector installed has no scope, and no audit runs it.

The meta description length reads the property of the page node on the server, and its issue opens the field
to fix.

## The original

v1 has one node type for every rule, and the `runtime` and `trigger` properties say where and when a rule
runs ([003](003-the-rule-type-selects-its-inspector.md)). The v1 meta description rule reads the rendered page.

The first version of this decision had three scopes: node, page and site. A node rule read the properties of a
content node, and a page rule read the rendered HTML. Both belong to the audit of a main resource, and they
differ only in where they run, which the kind of the inspector already states. So only three of the six
pairs of a scope and a kind could run: a server inspector of a page rule, or a foreign inspector of a node or
site rule, loaded and never ran.

## Why

The scope is how an inspector works, not a choice of the contributor who configures a rule: a regexp
inspector cannot run on rendered HTML because a mixin says so. A mixin would let a rule type declare a
scope that its inspector does not support, and would add a second place to change when an inspector
changes. Jahia also has no way to forbid a rule type from taking two scope mixins.

The scope follows the entry points that a contributor sees: what a main resource audit stores, and what the
site audit stores. Where a rule runs follows from its inspector, and needs no second statement.

The cost: a node type query cannot list the rules of one scope. The panel gets the rules of a scope through
the GraphQL API of content governance, which asks the inspectors.
