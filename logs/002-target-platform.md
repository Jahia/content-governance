# 002 — Jahia 8.2.2.9, app-shell 4, jContent 3.8.2+, no compatibility with v1

**Status:** accepted (2026-12-04), revised the same day after the team's review; revised by
[068](068-the-module-uses-libraries-and-needs-jahia-8-2-2-9.md): Jahia 8.2.2.9 at least; revised (2026-12-16):
nobody uses v1, so no upgrade path from v1

## Decision

Content governance 2 runs on Jahia 8.2.2.9 and later
([068](068-the-module-uses-libraries-and-needs-jahia-8-2-2-9.md)), with app-shell 4 and jContent 3.8.2 or later.
Both modules work on Jahia 8.2.2.x. The repository holds a reproducible development environment: Docker Compose
and a Jahia provisioning script, with the Digitall and Luxe demo sites.

The development environment runs the lowest version we support: `jahia/jahia-ee:8.2.2.9`, pinned by digest,
on MariaDB. That image ships app-shell 3.3.0 and jContent 3.6.2, so the provisioning installs app-shell
4.0.0, then jContent 3.8.2. `dev/jahia.sh` states the commands.

Version 2.0.0 of the same module, `content-governance`, is a breaking change with no migration code. Nobody uses
v1, so no upgrade path from v1 is planned or tested.

## Revision

The first version of this decision targeted Jahia 8.2.4, which has no release image yet. The team pushed
back: customers need content governance 2 on 8.2.2.x. The baseline is now the Jahia version of v1, and
the change is in the modules: app-shell 4 and jContent 3.8.

## The original

v1 requires Jahia 8.2.2.0 and jContent 3.7, and carries migration code from the three modules it
replaced and from its own earlier versions (`Legacy*` classes, `ccs:glossary` and `efnt:*` conversions,
pre-2.0.0 folder cleanup). The first version of this decision planned to move the custom rules of a customer
through the MCP server: an agent extracts them, the customer upgrades, then the agent pushes them back.

## Why

A clean break removes the migration code, and app-shell 4 with jContent 3.8 lets the front end start on
its target stack ([014](014-front-end-stack.md)). Keeping Jahia 8.2.2 keeps the module open to the customers of
that line.
