# content-governance 2

content-governance 2 is a redesign of the Jahia module content-governance, version 2.0.0, without
compatibility with v1 (`../content-governance`). The project is building its prototype
([001](logs/001-prototype-first.md)).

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
| [`dev/seed-rules.sh`](dev/seed-rules.sh)                        | Creates the domain folders and one rule of each rule type in the system site: `dev/seed-rules.sh <base-url>`.                                                 |
| [`dev/bench.sh`](dev/bench.sh)                                  | Times an audit of every row of a site, the reads, a second run, a site audit and a foreign audit: `dev/bench.sh <base-url> <site-key>`.                       |
| [`dev/make-bench-pages.sh`](dev/make-bench-pages.sh)            | Creates the bench pages in Digitall, the same dataset for every store: `dev/make-bench-pages.sh <base-url> [count]`.                                          |
| [`dev/store-contract.groovy`](dev/store-contract.groovy)        | The checks of the contract of the issue store (`IssueStore`), which run on the active store, inside Jahia.                                                    |
| [`dev/store-contract.sh`](dev/store-contract.sh)                | Runs the contract checks on a Jahia and prints PASS, FAIL or SKIP per check: `dev/store-contract.sh <base-url>`.                                              |

## Plan

The design starts with a prototype in four parts ([001](logs/001-prototype-first.md)):

1. The inspector SPI and the issue store.
2. The UI.
3. The AI inspectors, through ai-assistant.
4. The targets and the locators of an issue.

## Target platform

- Jahia 8.2.2.x or later.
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
dev/jahia.sh deploy               # installs the module, seeds the rules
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

`dev/jahia.sh down` stops the containers and keeps the data. `dev/jahia.sh reset` removes the
containers and their data.

`yarn format` formats the files with dprint, and `yarn format:check` checks them. dprint formats
Java with `palantir-java-format`, which `mise install` puts on the `PATH`.

## Credits

The icons of the rule types are in [`src/main/resources/icons/`](src/main/resources/icons/).

The icon of a rule type that checks the standard of an external project is the official logo of
that project, when its license allows commercial use:

| Icon                                 | Node type                        | Attribution                                                                                                         |
| ------------------------------------ | -------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| `contentgovernance_pageHtmlRule.png` | `contentgovernance:pageHtmlRule` | [HTML5 Logo by W3C](https://www.w3.org/html/logo/), under [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) |

The axe logo is a trademark of Deque Systems, Inc. Its
[trademark policy](https://www.deque.com/legal/trademarks/) requires written permission to use the
logo, so the accessibility rule uses a Flaticon icon instead.

The other icons come from the Basic Rounded Flat family of Magnific on
[Flaticon](https://www.flaticon.com). The [Flaticon license](https://www.flaticon.com/legal)
allows personal and commercial use, with this attribution:

| Icon                                       | Node type                              | Attribution                                                                                                                       |
| ------------------------------------------ | -------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| `contentgovernancemix_rules.png`           | `contentgovernancemix:rules`           | [Shield icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/shield)                                         |
| `contentgovernance_axeRule.png`            | `contentgovernance:axeRule`            | [Handicap icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/handicap)                                     |
| `contentgovernance_geoPageRule.png`        | `contentgovernance:geoPageRule`        | [Robot icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/robot)                                           |
| `contentgovernance_geoSiteRule.png`        | `contentgovernance:geoSiteRule`        | [Artificial intelligence icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/artificial-intelligence)       |
| `contentgovernance_ecodesignRule.png`      | `contentgovernance:ecodesignRule`      | [Leaf icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/leaf)                                             |
| `contentgovernance_linksRule.png`          | `contentgovernance:linksRule`          | [Link icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/link)                                             |
| `contentgovernance_readabilityRule.png`    | `contentgovernance:readabilityRule`    | [Study icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/study)                                           |
| `contentgovernance_richTextRule.png`       | `contentgovernance:richTextRule`       | [Text edit icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/text-edit)                                   |
| `contentgovernance_seoMetadataRule.png`    | `contentgovernance:seoMetadataRule`    | [Search engine icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/search-engine)                           |
| `contentgovernance_seoTagsRule.png`        | `contentgovernance:seoTagsRule`        | [Web development icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/web-development)                       |
| `contentgovernance_sitemapRule.png`        | `contentgovernance:sitemapRule`        | [Sitemap icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/sitemap)                                       |
| `contentgovernance_templateLabelsRule.png` | `contentgovernance:templateLabelsRule` | [Price tag icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/price-tag)                                   |
| `contentgovernance_regexpRule.png`         | `contentgovernance:regexpRule`         | [Font icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/font)                                             |
| `contentgovernance_translationsRule.png`   | `contentgovernance:translationsRule`   | [Extensible markup language icons created by Magnific - Flaticon](https://www.flaticon.com/free-icons/extensible-markup-language) |
