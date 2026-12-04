# 002 — Jahia 8.2.4, app-shell 4, jContent 3.8.2+, no compatibility with v1

**Status:** accepted (2026-12-04)

## Decision

Content governance 2 targets Jahia 8.2.4, app-shell 4 and jContent 3.8.2 or later. Customers on an older
Jahia stay on v1. The repository holds a reproducible development environment: Docker Compose and a
Jahia provisioning script, with the Digitall and Luxe demo sites.

Jahia 8.2.4 has no release image yet (Docker Hub stops at 8.2.3.7). The development environment runs
the `ghcr.io/jahia/jahia-ee-dev:8-SNAPSHOT` build of 8.2.4.0-SNAPSHOT, pinned by digest, on MariaDB. That
image ships jContent 3.9.1-SNAPSHOT, so the provisioning installs jContent 3.8.2, the lowest version we
support. `dev/jahia.sh` states the commands.

Version 2.0.0 of the same module, `content-governance`, is a breaking change with no migration code. A
customer moves their custom rules this way: an agent extracts them through the MCP server, the customer
upgrades, then the agent pushes the rules back through the MCP server. We test that upgrade path, even
though an agent makes it non-deterministic.

## The original

v1 requires Jahia 8.2.2.0 and jContent 3.7, and carries migration code from the three modules it
replaced and from its own earlier versions (`Legacy*` classes, `ccs:glossary` and `efnt:*` conversions,
pre-2.0.0 folder cleanup).

## Why

A clean break removes the migration code and lets the design use the current platform.
