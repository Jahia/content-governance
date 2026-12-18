# 045 — The API rates, and the browser presents

**Status:** accepted (2026-12-11); implemented (2026-12-11); revises
[016](016-issues-are-relevant-until-their-inputs-change.md) and extends
[022](022-the-api-rates-what-the-core-stored.md); revised by [055](055-the-title-of-a-rule-says-what-to-do.md): a
rule has no advice; revised (2026-12-16): `lastAudit` in the API; revised by
[070](070-a-long-list-keeps-its-first-issues.md): a submission keeps the first 100 issues of each check; revised (2026-12-16): severity and origin are enums

## Decision

A business rule runs on the server, and the GraphQL API returns its result. The browser shows that result,
and arranges it ([046](046-the-api-pages-sorts-and-counts-the-main-resources.md)). A review of the UI
found these rules in the browser. Each one moves to the API:

- **The state of a main resource**: relevant, outdated or not audited. The browser computes it now
  ([016](016-issues-are-relevant-until-their-inputs-change.md)) from the aggregated date of
  Jahia and from the `jcr:lastModified` of the rules. It reads the dates of the rules through the query of
  the labels, which falls back to no label when it fails. A failure then drops the dates of the rules, and
  an outdated main resource shows as relevant. The API returns the state.
- **The end of a main resource audit**: stored or lost. The browser compares the stamps with the audit id,
  and chooses the halves it waits for (`auditProgress.ts`). The server issued the foreign audit, so it
  knows which halves the audit needs. The API returns the state of an audit by its id.
- **The labels of the rules and of the checks**. `ContentGovernanceCheck.label` already labels a check.
  The browser also reads every rule type, and labels the checks again with its own test of a label that
  Jahia gives back as the name (`labels.ts`). It reads the title, the advice and the date of change of each
  rule with a query of the JCR, with its own fallback to the English title and to the name. The rule of
  the API returns its title, its advice and its date of change, and the browser keeps one label per check.
  Since [055](055-the-title-of-a-rule-says-what-to-do.md), a rule has no advice.
- **The defaults of the settings of a rule**. The CND, the inspectors and the browser hold the same
  defaults, such as `maxRequests` 70 or `minWords` 50 (`page.ts`, `ecodesign.ts`, `geoPage.ts`). The rules
  of a foreign audit come with the value of every setting, defaults included, and the browser holds none.

Kept in the browser:

- **The first issues of each check**. The browser cuts each check of a group to its first 100 issues before it
  sends them, and `ForeignRunner` cuts any submission the same way
  ([070](070-a-long-list-keeps-its-first-issues.md)).

Open:

- A foreign half whose submission never reaches the server, such as on a network failure, runs until its
  foreign audit expires, after 15 minutes: the server cannot tell it from a slow browser. The panel waits until
  then, unless its next read of the state fails too and ends the audit in the panel with an error. The
  developer accepted it on 2026-12-11: it happens, and the expiry ends it.
- The store keeps one running audit per main resource, language and origin
  ([021](021-the-halves-of-an-audit-meet-in-the-store.md)), under a unique index. A later audit that replaces
  the foreign half of an earlier one leaves no trace of it, so the earlier audit reads as stored once its
  server half stored, even when the store then ignores its foreign issues as older. Keeping the replaced
  running audit, expired, needs a change of the table. Accepted on 2026-12-11: the unique index covers the
  audit id too, and `IssueStore.start` expires the running audit it replaces, as `expire` does, instead of
  deleting it; the rule of the state then reads the replaced half as lost. `start` purges the running audits
  expired for more than a day, and the lock on the main resource keeps one live running audit per origin.
  Settled on 2026-12-11: implemented, see **The replaced running audit** below.

## Implemented

- **The state**: `ContentGovernanceMainResource.state`, of the enum `ContentGovernanceState`: `RELEVANT`,
  `OUTDATED` or `NOT_AUDITED`, the style of the other values of the API, such as `MAJOR`. The rule is the rule
  of [016](016-issues-are-relevant-until-their-inputs-change.md).
  - The field is computed when a query asks for it, so `mainResources` pays nothing without it. A main resource
    with no stamp needs no walk.
  - The aggregated date is the one of the GraphQL API of Jahia: the field calls
    `GqlJcrNodeImpl.getAggregatedLastModifiedDate` with the same filter, in the session of the reader.
  - The rules carry their `jcr:lastModified` (`Rule.lastModified`), read with the rules, so no side query can
    drop it. A failed walk fails the field, and no state shows.
  - The field is null for the row of the site (`site`): the state of the site rules stays open
    ([016](016-issues-are-relevant-until-their-inputs-change.md)).
- **The labels**: `ContentGovernanceRule.title(interfaceLanguage): String!`, in the language of the reader, then in
  English, then the node name as words; `advice(interfaceLanguage): String`, with the same fallback and no name;
  `lastModified: String`, ISO-8601. The browser reads no node type and no rule node: a check is labelled by
  `ContentGovernanceCheck.label`, else by its id as words. A rule always has a title, so no label of a rule type
  shows. The titles and the advice of the rules are read with the domain folders, once for one request (`Domains`),
  as the domains are read ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)). Since
  [055](055-the-title-of-a-rule-says-what-to-do.md), the field `advice` is gone, and `Domains` reads the titles
  only.
- `checkTree` no longer shows the issues of a check that its rule does not enable: the API returns none.
- **Severity and origin are enums (2026-12-16)**: `ContentGovernanceSeverity` (`MAJOR`, `MINOR`) and
  `ContentGovernanceOrigin` (`SERVER`, `FOREIGN`), on the issues, the audits and the running audits. After the
  first release, a `String!` that became an enum would break a client, and a value added to an enum does not. The
  browser still counts a severity that it does not know as minor, for a bundle older than the server.
- **The end of an audit**: `ContentGovernanceMainResource.auditState(auditId: String!)`, of the enum
  `ContentGovernanceAuditState`: `RUNNING`, `STORED` or `LOST`, read on the row of the main resource in the
  language of the audit. The panel and the site view read it every 2 seconds after the foreign half, until it is
  no longer `RUNNING`. `auditProgress.ts` is gone.
  - The server reads the store only. A half is lost when its running audit expired, and runs while its running
    audit has not. With no half lost or running, the audit is stored when its server half stored, and lost
    otherwise: a later audit replaced its server half. An audit id that the store does not know is lost.
    Since the change of **The replaced running audit** below, a replaced half reads as lost through its
    expired running audit, and the last case is an audit whose running audits the store purged after a day.
  - Every audit has a server half, and a foreign half only when `auditPage` starts its running audit, which it
    does when the site has foreign rules. So the server needs no record of the halves of an audit.
  - A lost half wins over a running one. The panel stops at once, and shows the server half among the running
    audits until it stores.
  - **How the server learns that a foreign half will not come**: when it refuses the issues of a submission
    from the user and with the token of the foreign audit, it expires the running audit of the foreign half at
    once (`IssueStore.expire`: its expiry becomes its start). The next read returns `LOST`. A submission with
    a wrong token or from another user changes nothing: `submitForeignIssues` checks both first
    (`ForeignRunner.authenticate`). The foreign audit stays open as before, so a later valid submission stores
    the issues, and the audit reads as stored.
  - A browser that cannot run a rule, or cannot render the page, reports its rules as failed, and the server
    accepts that ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)). Only a refusal or a network failure
    makes a submission fail as a whole, and the server learns of the refusal.
- **The defaults**: the rule loader resolves every setting of a rule: the value of its node, else the default
  of the property in the CND, read from the node type (`ExtendedPropertyDefinition.getDefaultValues`).
  `Rule.properties` carries them, and so do `ContentGovernanceRule.properties` and `foreignAudit.rules`.
  - The default in the CND is the single source. Content Editor needs it to fill a new rule, so it exists in
    any case, and it is the value that a contributor sees. A constant in each inspector would be a second copy
    of it. A rule saved before its rule type had a setting takes the default too.
  - The inspectors and the browser hold no default. A missing setting is an error of its rule:
    `Common.setting` and `Common.flag` throw, and so does `setting` in `page.ts`. A server inspector then
    fails its rules, the browser reports the rule as failed, and the foreign runner refuses an issue that it
    cannot check. The flags `mustMatch` and `checkExternalLinks` follow the same rule.
  - `RuleTypesTest` checks that every `long` or `boolean` property of a rule type has a default.
- **The replaced running audit** (2026-12-11), the second open point:
  - The unique index of `jahia_content_governance_running` covers the audit id: `(main_resource_uuid, lang,
    origin, audit_id)`, in the six `01-content-governance-schema.resolved.sql`, which are written by hand. The
    module is not released, so the first script changed, and no script was added. The patcher runs a script
    once, so a Jahia that ran the former script keeps the former index, and the second start of a main
    resource fails there with a duplicate key: reset it. The development Jahia was reset on 2026-12-11.
  - `IssueStore.start` expires each running audit of its main resource, language and origin that is still
    live at its own start: the expiry of the replaced audit becomes its start, as `expire` does. The rule of
    the state needs no change: a lost half wins, so the replaced audit reads `LOST` from the later start on.
  - A replacement that the store ignores as older expires the running audit of its half, instead of deleting
    it, so a replaced half that submits late stays lost. A replacement that the store keeps deletes it, as
    before: its issues are stored, and its audit can read as stored.
  - `start` deletes the running audits of every main resource that expired more than a day before the start
    of the new audit. The store reads no clock: the day counts from that start.
  - The lock on the resource row, which `start` already takes, makes the expiry and the insert one step, so a
    main resource keeps one live running audit per language and origin. `findRunning` returns the expired
    ones too, ordered by main resource, origin, then the order in which they started.
    `AuditService.mainResources` splits them by their expiry, so `running` and the site view show the live
    one only, and `auditState` reads both.
  - Tested: `DatabaseIssueStoreTest` (a later start, a replaced half that submits late, the purge, on Derby),
    `GqlAuditStateTest` (the replaced half `LOST` while the later audit is `RUNNING`, then `STORED`), and
    three checks of `dev/store-contract.groovy`: the 50 checks pass on MariaDB.
  - Measured on 2026-12-11 on the store of the development Jahia, MariaDB 10.11, on
    `/sites/digitall/home/about`: audit A started, and its server half stored at once. Audit B started 0.1
    second later, before A submitted its foreign half. A read `LOST` at once, and B `RUNNING`. Once the
    foreign half of B stored, B read `STORED`. The foreign half of A then submitted: the store ignored it as
    older, and A still read `LOST`. Its row stays with `expires_at` equal to `started_at`. Before the
    change, read in the code, A read `STORED` from the start of B on.
  - The contract dates its running audits on 2026-12-07, more than a day ago: an audit that starts during a
    run of the contract purges them, and its checks of the running audits fail.

## The original

v1 computes the counts of an audit when it stores it
([009](009-foreign-issues-are-bound-to-an-audit.md)), and its browser reads the aggregated date of a page
next to its stored audits (`auditHistory.js`).

## Why

A rule in two places drifts, and a failure of a side query changes a business result without a word. Every other
client of the API, such as the MCP server, would have to copy the rule.
[016](016-issues-are-relevant-until-their-inputs-change.md) kept the state in the browser as the cheapest step. The
review showed what that step costs.
