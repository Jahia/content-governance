# 018 — A rule has one or many checks, and each check holds its severity

**Status:** accepted (2026-12-08); details open

## Decision

A rule type declares a fixed list of checks. Each check has an id and finds one kind of problem. A rule
holds one property per check, and its value is `major`, `minor` or `disabled`. Each issue comes from one
check of one rule.

- The axe-core rule type has one check per axe rule, about 100. Its form in jContent is one long list. A
  contributor who wants some checks in one domain and others in another creates one axe rule in each
  domain. The same goes for sites: a site that needs other severities gets its own rule.
- The meta description rule type has two checks, too short and too long. One rule covers both, where the
  prototype first needed two rules.
- The regexp, sitemap and page weight rule types have one check each.
- The regexp rule type has one check, `match`, and a boolean setting, `mustMatch`. When it is false, the
  rule reports each match of its pattern, as a forbidden term. When it is true, the rule reports each value
  that does not match, as required text, and a node with no value for the property creates no issue. A rule
  without the setting, saved before it existed, reads false. A second check, `noMatch`, was considered and
  declined (2026-12-09): a rule that requires one text and forbids another is two rules. The issues of a
  required text carry `problem: missing`, and their message key is `match.missing`, as the sitemap
  inspector does for its problems.

The inspector declares the checks of each rule type with its scope
([019](019-a-rule-type-is-a-node-type-and-an-inspector.md)). The id of a check is the name of its property. A
check takes the id of the rule of its source when it has one, such as the axe-core rule `image-alt`, and is in
camelCase otherwise, such as `followLinks` (2026-12-17). Until 2026-12-17 an axe check was in camelCase too,
`imageAlt`, because the CND lexer of Jahia reads a hyphen as a token of its own. A quoted name keeps it: the CND
writes `- 'image-alt' (...)`. A JCR-SQL2 query that names such a property writes it in brackets, `[image-alt]`. A
check cannot take the name of a property of `contentgovernance:checkGroup`, which `GroupTypesTest` refuses. A
rule with no enabled check does not run.

An issue carries the uuid of its rule and the id of its check, and no severity. Its severity is read from
the rule when someone reads the issue:

- A change of severity needs no new audit and makes no page outdated
  ([016](016-issues-are-relevant-until-their-inputs-change.md)).
- A check that a contributor enables makes the pages outdated: their issues for it are missing.
- The stored issues of a check that a contributor disables are hidden, and the next audit of the rule removes
  them. When every check of a rule is disabled, the rule no longer loads and runs no more: its issues stay
  hidden in the store until the rule is removed.

A disabled check does not run. The axe inspector gives axe-core only the enabled checks, and the foreign
runner refuses an issue of a check that is not enabled
([009](009-foreign-issues-are-bound-to-an-audit.md)).

A check that a later version adds has no property on the rules that exist, and a missing property means disabled.
An upgrade never changes an existing rule ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)), so the
release notes list the new checks, and contributors enable them.

The id of a check is the message code of its issues ([015](015-every-text-is-translated.md)). The labels of
the check properties come from resource bundles, which a build step can generate from the 17 locale files of
axe-core.

When two rules enable the same check, each one creates its own issue for the same problem. The panel shows
both.

Open:

- The full list of axe checks. The prototype declares five.
- How the form of 100 checks is split into sections, for example by axe tag (WCAG A, WCAG AA, best practice).
- What happens to the property of a check that a later version removes, since Jahia warns about a stored
  value with no definition.
- The severity of each check in the rules that Jahia ships.

## The original

A rule has one `severity` (critical, serious, moderate or minor, from axe-core) and a `blocking` flag, and a
model can give an issue its own severity ([010](010-severity-never-blocks.md)).

## Why

The severity answers "must I fix this?", which is the choice of the contributor
([010](010-severity-never-blocks.md)). The inspector cannot make it: one regexp inspector serves a rule on a
competitor's name, which is major, and a rule on "click here", which is minor. A severity copied into each
stored issue goes stale when a contributor changes the rule.

One rule per axe rule makes about 100 nodes to open one by one. Checks keep one rule type with many kinds of
problems in one form, and the panel groups the issues by rule, then by check.
