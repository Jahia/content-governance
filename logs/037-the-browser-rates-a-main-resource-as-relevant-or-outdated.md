# 037 — The browser rates a main resource as relevant, outdated or not audited

**Status:** accepted (2026-12-10); revised by [045](045-the-api-rates-and-the-browser-presents.md): the state moves to the API;
by [057](057-the-panel-reads-quietly.md): the chip Outdated is grey

## Decision

The UI shows the state of the stored issues of a main resource
([016](016-issues-are-relevant-until-their-inputs-change.md)) and computes it when it reads them:

- **Not audited**: `audits` lists no stamp.
- Otherwise, the UI takes the latest stamp of each origin, server and foreign, and the oldest of them: the
  start of the oldest half of the last audit. The main resource is **outdated** when its last change comes
  at or after that start, and **relevant** before it.
- The last change is the latest of two dates:
  - the aggregated date of change of the main resource, in the content language, which the GraphQL API of
    Jahia computes when it is read: `aggregatedLastModifiedDate(language, recursionTypesFilter: {multi:
    NONE, types: ["jnt:page", "jmix:mainResource"]})`. It walks the content of the main resource and stops
    at sub-pages and at main resources, as an audit does.
  - the latest `jcr:lastModified` of the rules of main resources of the site. A change to any of these
    rules makes every main resource of the site outdated.
- The panel shows the state with the date and the user of the last audit, and says what to do: "audit
  again to update the issues". After a contributor closes Content Editor, the panel reads the issues again,
  so an edit shows the main resource as outdated at once.
- The site page computes the state of the rows it shows only, 25 by default, since the aggregated date
  costs a walk of the content of each main resource.

The Java is unchanged: the UI reads Jahia dates through the GraphQL API of Jahia.

Declined:

- **A `state` field in the API of content governance.** The rating belongs to the API
  ([022](022-the-api-rates-what-the-core-stored.md)), but the core reads no date of change yet, and
  [jahia-private#4164](https://github.com/Jahia/jahia-private/issues/4164) will store the aggregated date.
  The browser rating is the cheapest step until then.
- **Only the rules that created issues make a page outdated.** A rule that finds nothing on a page today
  may find an issue after its change, so every rule counts.

Open:

- A deleted rule does not make a main resource outdated: the UI cannot see its date.
- A rule of the site scope does not make the site rules outdated: the site section shows the date of its
  last audit only.
- The counts of the site page do not count the outdated rows, since the UI rates only the rows it shows.
- The rating moves to the API once the core reads `j:aggregatedLastModified`.

## The original

v1 shows the date of the latest audit of a page, and reads the aggregated date of change of the page,
stopping at sub-pages, next to its stored audits (`auditHistory.js`).

## Why

A contributor trusts a count only if they know it describes the page as it is now. The dates exist in
Jahia already, so the UI can rate each main resource before the core stores the dates it needs.
