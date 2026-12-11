# 003 — The rule type selects its inspector

**Status:** accepted (2026-12-04), revised on 2026-12-08; revised by [055](055-the-title-of-a-rule-says-what-to-do.md): a rule has no advice; revised by
[058](058-a-system-rule-names-the-sites-it-skips.md): a rule names the sites it excludes

## Decision

Every rule is a JCR node whose type extends one abstract node type, `contentgovernance:rule`. That type holds
the common properties: the sites the rule applies to, its label and its advice. Since [055](055-the-title-of-a-rule-says-what-to-do.md), a rule has no
advice: its title says what to do. Since [058](058-a-system-rule-names-the-sites-it-skips.md), a rule names the sites where it
does not apply, `excludedSites`.

Each concrete node type is a rule type, and a node is a configured instance of it. The rule type selects the
inspector: a regexp rule type is handled by the regexp inspector, and an AI classifier rule type by
whatever inspector registers for it. Several rules of one type are normal (two regexp rules). A rule type
declares one or many checks, and the rule sets the severity of each ([018](018-a-rule-has-checks.md)). A
problem that needs its own code, such as broken links, gets its own rule type rather than a generic "code rule" with a
string that names its code.

An inspector is an OSGi component. It declares the one rule type it handles and its scope
([017](017-the-inspector-decides-the-scope.md)). It is one of two kinds: a server inspector inspects a batch
of its rules at once on the server and creates their issues, and a foreign inspector validates the issues
that a browser or a third party reports. Content governance owns the two runners that host them: the server
runner batches the server inspectors, and the foreign runner binds a foreign audit to its token
([009](009-foreign-issues-are-bound-to-an-audit.md)). The other parts of a rule type attach to the inspector
as values: the texts of its issues ([015](015-every-text-is-translated.md)) and, in part 3, its fixer. An
inspector extends no runner: its kind adds one method and no code.

Content governance declares the AI classifier rule types, but their inspectors live in ai-assistant.

## Revision

The first version named this component a runner, which declared its node types and produced the issues. It
then became a lens, when it also took the texts of its issues and the fixes. It is now an inspector,
because it inspects rules ([glossary](glossary.md)). A runner now names where an inspector runs, on the
server or outside it, and content governance provides both.

## The original

One type, `ccs:contentRule`, holds every rule. Its kind is spread over five properties and three
mixins: `checkType` (PATTERN, AI, CODE), `evaluator` (a string naming an OSGi `ContentCheck` or a JS
check), `runtime` (server or browser), `trigger` (auto or manual), `view` (card, fact, score) and the
dynamic fieldsets `ccsmix:patternCheck`, `ccsmix:aiCheck` and `ccsmix:codeCheck`.

## Why

Constraint 7 of the brief: the node type defines how its rules run, through its inspector. The type system
then carries the fields of each rule type, and jContent shows the right form with no dynamic fieldset. A rule
can no longer name an evaluator that does not fit its fields.
