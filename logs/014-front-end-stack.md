# 014 — The front-end stack

**Status:** accepted (2026-12-04), revised on 2026-12-11: the browser mode of Vitest, mise for the Java
formatter

## Decision

The front end starts on the Jahia front-end baseline that the team approved on 2026-12-03
([Jahia/cortex#2361](https://github.com/Jahia/cortex/pull/2361), skill `jahia-frontend-baseline`):

| Item                  | Target                                                                     | Setup                                                                                                                                                                                                                                                                                                                                                                                                   |
| --------------------- | -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Types                 | TypeScript, `strict: true`                                                 | Every file is `.ts` or `.tsx`, with no `propTypes`                                                                                                                                                                                                                                                                                                                                                      |
| GraphQL               | gql.tada                                                                   | Introspect `/modules/graphql` of the local Jahia into a committed `schema.graphql`. In `tsconfig.json`, set the plugin `gql.tada/ts-plugin` with one unnamed schema and `tadaOutputLocation: ./src/javascript/graphql-env.d.ts`. Run `gql.tada generate-output` before `tsc`. Queries use `graphql()` from `gql.tada`, fragments use `readFragment`, and data is typed with `FragmentOf` or `ResultOf`. |
| Unit tests            | Vitest                                                                     | A test checks a behaviour, not the code it duplicates                                                                                                                                                                                                                                                                                                                                                   |
| Tests that need a DOM | The browser mode of Vitest, with `@vitest/browser-playwright` and Chromium | `vitest.config.ts` has two projects: `node` runs `*.test.ts`, and `browser` runs `*.browser.test.ts` in headless Chromium. `yarn test` runs both. Once per machine, `yarn playwright install chromium`, or set `PLAYWRIGHT_BROWSERS_PATH` to a folder that holds the Chromium of the installed `playwright`.                                                                                            |
| Styles                | CSS modules                                                                | `*.module.css`, imported as an object                                                                                                                                                                                                                                                                                                                                                                   |
| UI library            | Moonstone, `@jahia/moonstone`                                              | No `@material-ui/*`, `@jahia/design-system-kit`, `@jahia/react-material` or GWT                                                                                                                                                                                                                                                                                                                         |
| Build                 | Vite, `@jahia/vite-federation-plugin`                                      | Ready for app-shell 5                                                                                                                                                                                                                                                                                                                                                                                   |
| Formatter             | dprint                                                                     | `dprint.json` extends `https://raw.githubusercontent.com/Jahia/jahia-dev/v1.0.0/dprint.json@f81ea3ed58ed5236d50d9a3a9fdb63d3df822a043bf2c22109b9f680199db0c3`. The checksum is required. Java goes through `palantir-java-format` on the `PATH`.                                                                                                                                                        |
| Tools                 | mise                                                                       | `mise.toml` pins Node.js 26 and the native `palantir-java-format` 2.103.0, as the README of Jahia/jahia-dev shows, and `mise install` installs them. dprint and oxlint come from `package.json`. `yarn format` formats the files, and `yarn format:check` checks them.                                                                                                                                  |
| Linter                | oxlint                                                                     | `oxlint.config.ts` at the root loads `oxlintrc.json` of Jahia/jahia-dev at `v1.0.0` by URL (see its README, "Linting with oxlint"). oxlint has no `import/no-unresolved`, so `tsc` and the build catch unresolved imports.                                                                                                                                                                              |

## Revision

[048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md) matches the elements of the preview in a parsed
edit frame. That needs `Document.parseHTMLUnsafe`, layout and selectors as a browser runs them, so its tests
run in Chromium rather than in a DOM emulated in Node. The developer accepted its dev dependencies on 2026-12-11, for the
third-party library process: `@vitest/browser-playwright` 5.1.2 (MIT) and `playwright` 1.65.2 (Apache-2.0), with
their transitive packages under MIT, ISC (`flatted`) and Apache-2.0 (`playwright-core`).

## The original

JavaScript and JSX with webpack and Module Federation, ESLint, Vitest, CSS modules, and `graphql-tag`
queries.

## Why

A new module starts on the target stack instead of migrating to it later.
