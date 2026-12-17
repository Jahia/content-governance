# content-governance 2

content-governance 2 is a redesign of the Jahia module content-governance, version 2.0.0, without
compatibility with v1 (`../content-governance`). The project is building its prototype
([069](logs/069-the-first-v2-release-is-a-prototype-whose-data-model-must-last.md)).

## Resources

| Resource                                                        | Content                                                                                                                                                       |
| --------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| [`prompt.md`](prompt.md)                                        | The brief of the redesign and its 16 constraints.                                                                                                             |
| [`logs/`](logs/README.md)                                       | One file per design decision, each compared with v1. [`logs/README.md`](logs/README.md) is the index.                                                         |
| [`logs/glossary.md`](logs/glossary.md)                          | The words of the design, and the words to avoid.                                                                                                              |
| [`logs/future-ideas.md`](logs/future-ideas.md)                  | The ideas that the prototype leaves out.                                                                                                                      |
| [Slide deck](https://claude.ai/artifact/D4MTHRzfUtPgpqS5m17Ugu) | One slide per difference between v1 and v2, then the architectural changes. The deck is for coworkers and needs no presenter.                                 |
| [`docker-compose.yml`](docker-compose.yml)                      | Jahia 8.2.2.9 and MariaDB 10.11 for development.                                                                                                              |
| [`dev/jahia.sh`](dev/jahia.sh)                                  | The script that starts, provisions, deploys to, stops and resets the development Jahia.                                                                       |
| [`dev/provisioning.yml`](dev/provisioning.yml)                  | The modules, the demo sites, and the module with `dev/enable-on-sites.groovy`, which enables it on Digitall and Luxe, that `dev/jahia.sh provision` installs. |
| [`dev/deploy.yml`](dev/deploy.yml)                              | The module that `dev/jahia.sh deploy` installs.                                                                                                               |
| [`dev/bench.sh`](dev/bench.sh)                                  | Times an audit of every row of a site, the reads, a second run, a site audit and a foreign audit: `dev/bench.sh <base-url> <site-key>`.                       |
| [`dev/make-bench-pages.sh`](dev/make-bench-pages.sh)            | Creates the bench pages in Digitall, the same dataset for every store: `dev/make-bench-pages.sh <base-url> [count]`.                                          |
| [`dev/store-contract.groovy`](dev/store-contract.groovy)        | The checks of the contract of the issue store (`IssueStore`), which run on the active store, inside Jahia.                                                    |
| [`dev/store-contract.sh`](dev/store-contract.sh)                | Runs the contract checks on a Jahia and prints PASS, FAIL or SKIP per check: `dev/store-contract.sh <base-url>`.                                              |

## Plan

The design starts with a prototype in four parts ([069](logs/069-the-first-v2-release-is-a-prototype-whose-data-model-must-last.md)):

1. The inspector SPI and the issue store.
2. The UI.
3. The AI inspectors, through ai-assistant.
4. The targets and the locators of an issue.

## Target platform

- Jahia 8.2.2.9 or later.
- app-shell 4 and jContent 3.8.2 or later.
- The front-end stack of [014](logs/014-front-end-stack.md): TypeScript, gql.tada, Vitest, CSS
  modules, Moonstone, Vite, dprint and oxlint.

## Development environment

You need Docker, [mise](https://mise.jdx.dev/) and a Jahia license file.

```bash
mise install                      # installs Node.js and palantir-java-format, from mise.toml
dev/jahia.sh init <license.xml>   # writes .env, which git ignores
dev/jahia.sh up                   # starts Jahia and MariaDB, then waits until Jahia answers
mvn clean install
dev/jahia.sh provision            # run once, on a new environment
dev/jahia.sh deploy               # installs the module
```

Jahia answers at http://localhost:8080 with the user `root` and the password `root1234`. The Java
debugger listens on port 8000.

`dev/jahia.sh provision` installs these modules and sites:

- app-shell 4.0.0 and jContent 3.8.2, in place of the versions that the image ships.
- mcp-server 0.5.0, at `/modules/mcp`.
- The Digitall 3.0.0 site, with its modules and its users.
- The Luxe 1.1.0 site, a JavaScript module.
- The module that `mvn clean install` built, enabled on Digitall and Luxe.

`dev/jahia.sh deploy` installs the module again and leaves the sites alone: a site where you disabled
the module keeps it disabled.

The first start of the module seeds the groups of checks of the system site, once. Remove the
`content-governance` folder of a system site that an older build seeded, then deploy.

`dev/jahia.sh down` stops the containers and keeps the data. `dev/jahia.sh reset` removes the
containers and their data.

`yarn format` formats the files with dprint, and `yarn format:check` checks them. dprint formats
Java with `palantir-java-format`, which `mise install` puts on the `PATH`.

## Groups of checks

The groups of checks live under one root, `contents/content-governance`, which holds two nodes:

- `page-level` holds the domains, and each domain holds page groups. A page group checks a page or
  another main resource. The panel and the pages view show its domain as a tab.
- `site-level` holds the site groups directly, with no domain. A site group checks the site itself,
  such as its sitemap. The site audit lists them.

The type of a group sets where it goes: the 10 page group types fit in a domain only, and the
`site` group type fits in `site-level` only. The groups of the system site apply to every site but
the sites that a group excludes. The groups of another site apply to that site only.

- **The system site gets the defaults once.** The first start of the module creates the root, its
  two nodes, the four domains with one group of each of the 10 page group types, and one `site`
  group under `site-level`, in the system site. It never runs again: an upgrade does not bring back
  a domain or a group that you renamed or deleted.
- **A site gets no node.** Enabling the module on a site creates nothing in it. The module reads a
  tree of the same shape in a site, but nothing creates one there.
- **Domains merge by node name.** A domain of a site and a domain of the system site with the same
  node name, such as `seo-geo`, are one tab of the panel and of the pages view. A domain with
  another name is a tab of its own.
- **Site groups add up.** The site audit runs the site groups of the system site and of the site.
- **Disabling with purge deletes the trees for good.** When the Module Manager disables the module
  on a site and deletes its content, it deletes the root of that site, its domains and its groups,
  in both workspaces. On the system site, the default groups do not come back.

## Credits

The icons of the group types are in [`src/main/resources/icons/`](src/main/resources/icons/).

The icon of a group type that checks the standard of an external project is the official logo of
that project, when its license allows commercial use.

The axe logo is a trademark of Deque Systems, Inc. Its
[trademark policy](https://www.deque.com/legal/trademarks/) requires written permission to use the
logo, so the axe group types use other icons. The icons of WCAG A and WCAG AA show the level in
white on green, and were drawn for the module.

The other icons come from [Flaticon](https://www.flaticon.com): the Basic Rounded Flat family of
Magnific, and the accessibility icon of Stockio. The [Flaticon license](https://www.flaticon.com/legal)
allows personal and commercial use, with this attribution:

| Icon                                         | Node type                                | Attribution                                                                                                                       |
| -------------------------------------------- | ---------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| `contentgovernance_root.png`                 | `contentgovernance:root`                 | [Shield icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/shield)                                         |
| `contentgovernance_a11yBestPractices.png`    | `contentgovernance:a11yBestPractices`    | [Accessability icons created by Stockio - Flaticon](https://www.flaticon.com/free-icons/accessability)                            |
| `contentgovernance_ecodesign.png`            | `contentgovernance:ecodesign`            | [Leaf icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/leaf)                                             |
| `contentgovernance_links.png`                | `contentgovernance:links`                | [Link icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/link)                                             |
| `contentgovernance_readability.png`          | `contentgovernance:readability`          | [Study icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/study)                                           |
| `contentgovernance_writingBestPractices.png` | `contentgovernance:writingBestPractices` | [Study icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/study)                                           |
| `contentgovernance_seo.png`                  | `contentgovernance:seo`                  | [Search engine icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/search-engine)                           |
| `contentgovernance_seoBestPractices.png`     | `contentgovernance:seoBestPractices`     | [Search engine icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/search-engine)                           |
| `contentgovernance_site.png`                 | `contentgovernance:site`                 | [Sitemap icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/sitemap)                                       |
| `contentgovernance_translations.png`         | `contentgovernance:translations`         | [Extensible markup language icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/extensible-markup-language) |
