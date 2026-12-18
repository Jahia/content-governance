# 012 — `contentgovernance` and `contentgovernancemix` as the namespaces

**Status:** accepted (2026-12-04)

## Decision

The node types use readable prefixes, not cryptic short ones. There are two namespaces: one for node types
and one for mixins, because a single prefix gives no way to tell from an identifier whether it names a
type or a mixin. The prefixes are `contentgovernance` for node types, such as `contentgovernance:rule`,
and `contentgovernancemix` for mixins. The node types take no `nt` suffix.

The Java code stays in the package `org.jahia.community.contentgovernance`, and the Maven groupId stays
`org.jahia.community`, as in v1.

## The original

v1 uses `ccs` and `ccsmix`, inherited from Content Compliance Scan, and `efnt` and `efmix` from
editorial-frame.

## Why

A readable name says what owns a type. There is no good reason for a short one.
