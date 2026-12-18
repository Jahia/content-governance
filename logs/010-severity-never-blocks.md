# 010 — Two severities, major and minor, and none blocks publication

**Status:** accepted (2026-12-04), revised on 2026-12-07

## Decision

Nothing effectively blocks publication. Each issue has a severity, which the panel shows and sorts by. We
start with two: `major` and `minor`. The rule sets the severity of each of its checks
([018](018-a-rule-has-checks.md)).

A new severity is a change to content-governance itself, not a configuration. Customers cannot add one.

## Revision

The first version named the two severities `critical` and `suggestion`. They are now `major` and `minor`, with the
same meanings: a major issue is one the contributor must fix, a minor issue is nice to fix.

## The original

A rule has a `severity` (critical, serious, moderate or minor, from axe-core) and a separate `blocking`
flag, which "stops the publication of the content". A model can also give an issue its own severity. The
publish menu shows a "Review before publishing" line that never blocks.

## Why

Constraint 14 of the brief asks for severities, and enforcement at publication is out of scope. Two
severities answer the question a contributor asks ("must I fix this?"), and adding a third stays a small code
change. The four impacts of axe-core gave distinctions that contributors did not act on.
