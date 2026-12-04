# 003 — The node type of a rule selects its runner

**Status:** accepted (2026-12-04)

## Decision

Every rule is a JCR node whose type extends one abstract rule type. That super-type holds the common
properties, such as the level, the sites it applies to, its label and its advice.

Each concrete node type is a "rule class", and a node is a configured instance of it. The node type
selects the runner: a regexp rule type is run by the regexp runner, and an AI classifier rule type is run
by whatever runner registers for it. Several nodes of one type are normal (two regexp rules). A coded
check, such as broken links, gets its own node type rather than a generic "code rule" with a string that
names its check.

Content governance declares the AI classifier rule type, but its runner lives in ai-assistant.

## The original

One type, `ccs:contentRule`, holds every rule. Its kind is spread over five properties and three
mixins: `checkType` (PATTERN, AI, CODE), `evaluator` (a string naming an OSGi `ContentCheck` or a JS
check), `runtime` (server or browser), `trigger` (auto or manual), `view` (card, fact, score) and the
dynamic fieldsets `ccsmix:patternCheck`, `ccsmix:aiCheck` and `ccsmix:codeCheck`.

## Why

Constraint 7 of the brief: the node type defines the runner. The type system then carries the fields of
each kind of rule, and jContent shows the right form with no dynamic fieldset. A rule can no longer name a
check that does not fit its fields.
