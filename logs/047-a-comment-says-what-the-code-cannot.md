# 047 — A comment says what the code cannot

**Status:** accepted (2026-12-11)

## Decision

The code keeps a comment only when it says something that the code does not: a justification, a quirk of a
specification or of a unit, a trap that a reader would fall into. A comment that restates the code in English
goes, and so does a docblock that repeats the name of what it documents.

- Java, TypeScript, CSS, Groovy and shell follow the rule.
- A `@GraphQLDescription` stays when it tells a client what the name does not, such as a unit, a default, a
  fallback order or what null means. It goes when it repeats the name of its field.
- Why a design was chosen goes to its log, not to a comment.

## The original

v1 states no rule on comments.

## Why

A comment that restates the code adds nothing to read, and drifts when the code changes. The review of
[045](045-the-api-rates-and-the-browser-presents.md) found a doc comment of `checkTree` that described issues
which the API no longer returns.
