# 010 — Issues have levels, and none blocks publication

**Status:** accepted (2026-12-04)

## Decision

Nothing effectively blocks publication. Issues have levels, which the UI shows and sorts by. We start
with two: `critical` and `suggestion`.

A new level is a change to content-governance itself, not a configuration. Customers cannot add one.

## The original

A rule has a `severity` (critical, serious, moderate or minor, from axe-core) and a separate `blocking`
flag, which "stops the publication of the content". A model can also give a finding its own severity. The
publish menu shows a "Review before publishing" line that never blocks.

## Why

Constraint 14 of the brief asks for levels, and enforcement at publication is out of scope. Two levels
answer the question a contributor asks ("must I fix this?"), and adding a third stays a small code change.
Four axe-core impact levels gave distinctions that contributors did not act on.
