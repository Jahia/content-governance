# 019 — A group type is a node type and an inspector that agree on names

**Status:** accepted (2026-12-08); two checks open; revised by [055](055-the-title-of-a-rule-says-what-to-do.md): a
group has no `advice`; revised by [058](058-a-system-rule-names-the-sites-it-skips.md): `excludedSites` replaces
`sites`; revised by [065](065-a-rule-is-a-group-of-checks.md): one inspector serves several group types; by
[066](066-groups-of-checks-live-in-a-tree-of-module-types.md): the supertype of the group type gives the scope; by
[064](064-a-numeric-check-holds-a-minor-and-a-major-threshold.md): a numeric check holds two thresholds; merges 003
and 017 (2026-12-16)

## Decision

A group type has two halves, written apart: a node type in a CND file, which gives the group its form in
jContent, and an inspector in Java, which reads the group. Only names tie them, so the names are the
contract. Whoever writes a group type writes both halves to these rules.

**The group type selects its inspector**

- Every group of checks is a JCR node whose type extends `contentgovernance:checkGroup`. Each concrete node type is
  a group type, and a node is a configured instance of it.
- The group type selects the inspector. Content governance finds the inspector of a group from the primary type
  of the group node. One inspector can serve several group types, such as the axe inspector and its five group
  types ([065](065-a-rule-is-a-group-of-checks.md)).
- A problem that needs its own code gets its own group type, rather than a generic "code group" with a string
  that names its code.
- An inspector is an OSGi component. It is one of two kinds, never both: the registry refuses one that is both.
  A server inspector inspects a batch of its groups at once on the server and creates their issues. A foreign
  inspector validates the issues that a browser or a third party reports
  ([009](009-foreign-issues-are-bound-to-an-audit.md)).
- Content governance owns the two runners that host them: the server runner batches the server inspectors, and
  the foreign runner binds a foreign audit to its token ([009](009-foreign-issues-are-bound-to-an-audit.md)). An
  inspector extends no runner: its kind adds one method and no code.
- The other parts of a group type attach to the inspector as values: the texts of its issues
  ([015](015-every-text-is-translated.md)) and, in part 3, its fixer
  ([069](069-the-first-v2-release-is-a-prototype-whose-data-model-must-last.md)).
- Content governance declares the AI classifier group types of part 3, but their inspectors live in
  ai-assistant.
- Two inspectors that serve the same node type do not add up: the one bound last replaces the other, and the
  registry logs a warning.
- A group whose node type has no inspector installed does not load, and no audit runs it.

**The scope**

The scope of a group is the audit that runs it and stores its issues. There are two scopes:

- **Main resource**: the group inspects a main resource, a page or a node of a type that extends
  `jmix:mainResource`, such as a news item. Its issues are stored under the main resource and show in its row of
  the site view.
- **Site**: the group inspects what belongs to the whole site, such as its sitemap or its `robots.txt`. Its issues
  are stored under the site node.

The supertype of the group type gives the scope: `contentgovernance:pageCheckGroup` or
`contentgovernance:siteCheckGroup` ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)). A group type
has one scope.

Where a group runs is a separate question, which the kind of its inspector answers. The two questions combine
freely:

| Scope         | Server inspector                                        | Foreign inspector                |
| ------------- | ------------------------------------------------------- | -------------------------------- |
| Main resource | SEO metadata and tags, Readability, Links, Translations | axe-core, Ecodesign              |
| Site          | Sitemap and AI search                                   | Not wired yet: no group needs it |

The panel audits the main resource it is open on, and a row of Page overview starts the same audit. The page Site
audit runs the site groups. The panel gets the groups of a scope through the GraphQL API of content governance,
which asks the inspectors.

**The node type**

- Its name is one of the node types that `Inspector.groupNodeTypes()` returns, such as `contentgovernance:wcagA`.
- It extends `contentgovernance:pageCheckGroup` or `contentgovernance:siteCheckGroup`, which give every group
  `jcr:title` ([044](044-rules-and-domains-take-their-title-from-jcr-title.md)) and `excludedSites`
  ([058](058-a-system-rule-names-the-sites-it-skips.md)).
- It declares, as properties, which checks of its inspector it holds
  ([065](065-a-rule-is-a-group-of-checks.md)).

**The checks**

[018](018-a-rule-has-checks.md) states what a check is: its id, its camelCase name, its message key, and a check
that a later version adds.

- A check with a severity is declared as `(string, choicelist[contentGovernanceSeverity]) = '<default>'
  autocreated`. Content governance provides the choice list initializer `contentGovernanceSeverity`, which lists
  `major`, `minor` and `disabled` with their labels in the language of the interface. A group type in another
  module names the same initializer and repeats no value.
- `major` and `minor` enable the check with that severity. Any other value disables it: `disabled`, a missing
  property, or a value that JCR accepted outside the list, since the initializer fills the form and does not
  constrain the value.
- A numeric check holds no severity property: it holds two thresholds, `<id>Minor` and `<id>Major`
  ([064](064-a-numeric-check-holds-a-minor-and-a-major-threshold.md)).
- Renaming a check hides the stored issues of the old id, as a disabled check does.
- An inspector declares at least one check. The registry refuses an inspector with none.

**The settings**

- Every other property of the node type is a setting of the group, such as `checkExternalLinks`.
  `CheckGroup.properties` gives its values, as strings. A foreign group also sends its settings to the browser.
- JCR checks the declared type when a contributor saves the group, so an inspector parses a `long` setting
  without guarding against text.
- These names are never settings: a name with a namespace prefix (`jcr:`, `j:` and the like), `excludedSites`,
  the ids of the checks and their thresholds. A setting never takes the name of a check. `GroupTypesTest` and
  `dev/group-forms.mjs` reserve `excludedSites`.
- A setting is not translated: groups load with no language, so an `i18n` property never reaches the inspector.
  A binary property never reaches it either.

Open:

- Nothing at run time checks that the node type declares a property for each check id. A misspelled id leaves
  its check disabled on every group, with no error. `GroupTypesTest` checks it for the group types of this module.
- That a session with no locale hides the translated properties, such as `jcr:title`, is not yet verified on a
  running Jahia. If it does not, they show as settings.

## The original

v1 has one node type for every rule, `ccs:contentRule`. Its kind is spread over five properties and three mixins:
`checkType` (PATTERN, AI, CODE), `evaluator` (a string naming an OSGi `ContentCheck` or a JS check), `runtime`
(server or browser), `trigger` (auto or manual), `view` (card, fact, score) and the dynamic fieldsets
`ccsmix:patternCheck`, `ccsmix:aiCheck` and `ccsmix:codeCheck`. Each runner reads the properties it knows by name.

The first version of this decision named the inspector a runner, then a lens. It had three scopes: node, page and
site. A node rule read the properties of a content node, and a page rule read the rendered HTML. Both belong to
the audit of a main resource, and they differ only in where they run, which the kind of the inspector already
states. Three mixins, `contentgovernancemix:contentRule`, `pageRule` and `siteRule`, carried the scope, and then
`Inspector.scope()` did, until [066](066-groups-of-checks-live-in-a-tree-of-module-types.md).

## Why

Constraint 7 of the brief: the node type defines how its groups run, through its inspector. The type system then
carries the fields of each group type, and jContent shows the right form with no dynamic fieldset. A group can no
longer name an evaluator that does not fit its fields. The 96 checks of axe-core are 96 choice lists
([018](018-a-rule-has-checks.md)). Neither half can read the other at build time, so a mismatch only shows when a
group runs, and every group rests on these names.

The scope is how an inspector works, not a choice of the contributor who configures a group. A mixin would let a
group type declare a scope that its inspector does not support. The scope follows the entry points that a
contributor sees: what a main resource audit stores, and what the site audit stores.
