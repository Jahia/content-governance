# 054 — A site where the module is disabled shows none of its entries

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md): when the button shows; and
[066](066-groups-of-checks-live-in-a-tree-of-module-types.md): a site where the module is off

## Decision

Disabling the module on a site, in Administration > Modules, is a change of the interface. It hides the
entries of the module on that site, and the API still accepts audits and queries for that site. The API would
refuse a disabled site only if a customer wants the module really disabled there.

On a site where the module is disabled, jContent shows none of the entries of the module:

- the **Content governance** button of the header, which opens the panel;
- the **Content governance** entry of the Additional menu of jContent, and its pages **Page overview** and
  **Site audit**. The address of one of the pages shows "App not found".

The system site keeps the module, since its content folders hold the rules of Jahia
([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)). jContent shows no Additional menu on the
system site.

The module is on a site when the installed modules of the site, as jContent reads them
(`installedModulesWithAllDependencies`), hold `content-governance`. A module enabled on the site that depends
on content-governance counts as enabling it, as for the apps of jContent.

Open:

- The API reads no module of a site. On a site where the module is disabled, it accepts what it accepts on a
  site where the module is on: the queries `rules(siteKey)`, `mainResource`, `mainResources`, `site` and
  `auditNode`, and the mutations `auditPage`, `submitForeignIssues` and `auditSite`, which store issues. Read
  in the code: no site was disabled after the build, so the calls were not measured on one.
- Disabling the module on a site deletes the site rules of that site. Jahia purges the nodes of the types of a
  module from a site where it is disabled. On 2026-12-11, disabling it on Digitall removed the rule
  `contents/content-governance/writing/about-in-titles` and logged a `NoSuchNodeTypeException` on the mixin
  `contentgovernancemix:rules`. Enabling the module again does not bring the rule back.
- `dev/jahia.sh deploy` enables the module on Digitall and Luxe where it is off (`enable-on-sites.groovy`), so
  a deploy undoes a disable on those sites. Accepted on 2026-12-11: the step moves to `provision`, so it runs
  on a fresh Jahia only, and a deploy keeps the sites where the developer disabled the module. Settled on
  2026-12-11: `provision` installs the module that `mvn install` built and runs `enable-on-sites.groovy`
  (`dev/provisioning.yml`), so `mvn clean install` comes first, and `deploy` installs the module and seeds
  the rules (`dev/deploy.yml`). Measured on the fresh development Jahia: `provision` enabled the module on
  Digitall and Luxe, and with the module disabled on Luxe, a `deploy` left it disabled there and enabled on
  Digitall.

## Implemented (2026-12-11)

- **The menu and the pages.** The three `adminRoute` of `init.tsx` declare
  `requireModuleInstalledOnSite`, which jContent 3.8.2 reads. Its Additional menu (`AdditionalAppsTree`)
  drops a route whose module is not on the site, with the routes under it, and its router
  (`AdditionalAppsRoute`) drops it too.
- **The header button.** jContent reads no such option for an `action`. The query
  `ContentGovernanceIsMainResource`, which the button sends for each path, also reads
  `site { installedModulesWithAllDependencies }` of the node, so the check adds no request
  ([052](052-an-audit-spares-the-exchanges-with-the-server.md)). The button shows when the node is a main
  resource and its site has the module.
- `MODULE` of `i18n.ts` names the module. The namespace of the translations has the same name: app-shell loads
  a namespace from the module of that name.

Verified on 2026-12-11 on Jahia 8.2.2 and jContent 3.8.2, in a jContent session:

- Digitall, where the module is on: the header button, and Content governance with Page overview and Site
  audit in the Additional menu.
- Digitall, during the 16 seconds when the module was off on it: no Content governance in the Additional
  menu, and "App not found" at `apps/contentGovernance/pages`.
- Luxe, with `content-governance` removed from the installed modules of Luxe in the answers that the browser
  received: no header button, no menu entry, and "App not found". The module was on Luxe on the server.

## The original

v1 declares `requireModuleInstalledOnSite` on its routes too. Its header action checks the site with
`useNodeChecks` of `@jahia/data-helper`, a query of its own.

## Why

On Luxe, where the module was disabled, the panel still opened and audited the page. The developer, on
2026-12-11: disabling the module on a site is a UI change, and the API still accepts audits and queries for
that site. The routes use the option that jContent reads for them, the same as v1 and the other apps of
jContent. The button reads the site in a query that it already sends, rather than in a query of its own as
v1 does.
