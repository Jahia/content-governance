# content-governance 2

content-governance 2 is a redesign of the Jahia module content-governance, version 2.0.0, without
compatibility with v1 (`../content-governance`). The project is in its design phase, and the
repository holds no module code yet.

## Resources

| Resource                                                        | Content                                                                                                                       |
| --------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| [`prompt.md`](prompt.md)                                        | The brief of the redesign and its 16 constraints.                                                                             |
| [`logs/`](logs/README.md)                                       | One file per design decision, each compared with v1. [`logs/README.md`](logs/README.md) is the index.                         |
| [`logs/future-ideas.md`](logs/future-ideas.md)                  | The ideas that the prototype leaves out.                                                                                      |
| [Slide deck](https://claude.ai/artifact/D4MTHRzfUtPgpqS5m17Ugu) | One slide per difference between v1 and v2, then the architectural changes. The deck is for coworkers and needs no presenter. |
| [`docker-compose.yml`](docker-compose.yml)                      | Jahia 8.2.2.9 and MariaDB 10.11 for development.                                                                              |
| [`dev/jahia.sh`](dev/jahia.sh)                                  | The script that starts, provisions, stops and resets the development Jahia.                                                   |
| [`dev/provisioning.yml`](dev/provisioning.yml)                  | The modules and the demo sites that `dev/jahia.sh provision` installs.                                                        |

## Plan

The design starts with a prototype in four parts ([001](logs/001-prototype-first.md)):

1. The runner SPI and the result store.
2. The UI.
3. The AI runners, through ai-assistant.
4. The targets and the locators of a finding.

## Target platform

- Jahia 8.2.2.x or later.
- app-shell 4 and jContent 3.8.2 or later.
- The front-end stack of [014](logs/014-front-end-stack.md): TypeScript, gql.tada, Vitest, CSS
  modules, Moonstone, Vite, dprint and oxlint.

## Development environment

You need Docker and a Jahia license file.

```bash
dev/jahia.sh init <license.xml>   # writes .env, which git ignores
dev/jahia.sh up                   # starts Jahia and MariaDB, then waits until Jahia answers
dev/jahia.sh provision            # run once, on a new environment
```

Jahia answers at http://localhost:8080 with the user `root` and the password `root1234`. The Java
debugger listens on port 8000.

`dev/jahia.sh provision` installs these modules and sites:

- app-shell 4.0.0 and jContent 3.8.2, in place of the versions that the image ships.
- mcp-server 0.5.0, at `/modules/mcp`.
- The Digitall 3.0.0 site, with its modules and its users.
- The Luxe 1.1.0 site, a JavaScript module.

`dev/jahia.sh down` stops the containers and keeps the data. `dev/jahia.sh reset` removes the
containers and their data.
