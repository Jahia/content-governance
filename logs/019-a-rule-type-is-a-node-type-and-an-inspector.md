# 019 — A rule type is a node type and an inspector that agree on names

**Status:** accepted (2026-12-08); two checks open; revised by [055](055-the-title-of-a-rule-says-what-to-do.md): a rule has no `advice`; revised by
[058](058-a-system-rule-names-the-sites-it-skips.md): `excludedSites` replaces `sites`

## Decision

A rule type has two halves, written apart: a node type in a CND file, which gives the rule its form in
jContent, and an inspector in Java, which reads the rule. Only names tie them, so the names are the
contract. Whoever writes a rule type writes both halves to these rules.

**The node type**

- Its name is what `Inspector.ruleNodeType()` returns, such as `contentgovernance:regexpRule`. Content
  governance finds the inspector of a rule from the primary type of the rule node.
- It extends `contentgovernance:rule` and nothing else
  ([017](017-the-inspector-decides-the-scope.md)), which gives every rule `sites`, `label` and `advice`.
  Since [055](055-the-title-of-a-rule-says-what-to-do.md), no `advice`. Since [058](058-a-system-rule-names-the-sites-it-skips.md),
  `excludedSites` in place of `sites`.
- A rule whose node type has no inspector installed does not load, and no audit runs it.

**The checks**

- Each id that `Inspector.checkIds()` returns is the name of one property of the node type, with no
  namespace prefix ([018](018-a-rule-has-checks.md)). Ids are camelCase, because the CND lexer of Jahia
  reads a hyphen as the start of a property definition.
- The property is declared as `(string, choicelist[contentGovernanceSeverity]) = '<default>' autocreated`.
  Content governance provides the choice list initializer `contentGovernanceSeverity`, which lists `major`,
  `minor` and `disabled` with their labels in the language of the interface. A rule type in another module
  names the same initializer and repeats no value.
- `major` and `minor` enable the check with that severity. Any other value disables it: `disabled`, a
  missing property, or a value that JCR accepted outside the list, since the initializer fills the form and
  does not constrain the value.
- A rule with no enabled check does not load.
- A check that a later version adds has no property on the rules that exist, because Jahia creates an
  `autocreated` property only with its node. The check stays disabled on those rules until a contributor
  sets it ([006](006-upgrades-only-add-rules.md)).
- The id of a check is also the id that its issues carry and the start of the key of its message in the bundle
  of the inspector, which adds the problem of the issue when it has one ([015](015-every-text-is-translated.md)). Renaming a check hides the stored issues of the old id,
  as a disabled check does.
- An inspector declares at least one check. The registry refuses an inspector with none.

**The settings**

- Every other property of the node type is a setting of the rule, such as `pattern` or `maxBytes`.
  `Rule.property(name)` gives its first value and `Rule.values(name)` all its values, as strings. A
  foreign rule also sends its settings to the browser.
- JCR checks the declared type when a contributor saves the rule, so an inspector parses a `long` setting
  without guarding against text. A missing setting reads as `null` or an empty list.
- These names are never settings: a name with a namespace prefix (`jcr:`, `j:` and the like), `sites`,
  `label`, `advice`, and the ids of the checks. A setting never takes the name of a check. Since [055](055-the-title-of-a-rule-says-what-to-do.md),
  `advice` is free: `RuleTypesTest` and `dev/rule-forms.mjs` reserve `sites` only. Since
  [058](058-a-system-rule-names-the-sites-it-skips.md), they reserve `excludedSites` only.
- A setting is not translated: rules load with no language, so an `i18n` property never reaches the
  inspector. A binary property never reaches it either.

**The inspector**

- It is a server inspector or a foreign inspector, never both. The registry refuses one that is both.
- Two inspectors that return the same rule node type do not add up: the one bound last replaces the
  other, and the registry logs a warning.

Open:

- Nothing checks that the node type declares a property for each check id. A misspelled id leaves its
  check disabled on every rule, with no error. The registry could compare the ids with the node type when
  it binds an inspector.
- That a session with no locale hides the translated properties, `label` and `advice`, is not yet
  verified on a running Jahia. If it does not, they show as settings. Since [055](055-the-title-of-a-rule-says-what-to-do.md), no `advice`.

## The original

v1 has one node type for every rule. Its `runtime` and `trigger` properties say where and when a rule runs
([003](003-the-rule-type-selects-its-inspector.md)), and each runner reads the properties it knows by name.

## Why

The node type gives each rule type its form in jContent with no custom interface: the 100 checks of axe-core
are 100 choice lists ([018](018-a-rule-has-checks.md)). The inspector gives it its code. Neither half can
read the other at build time, so a mismatch only shows when a rule runs, and every rule rests on these
names.
