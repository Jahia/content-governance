# 064 — A numeric check holds a minor and a major threshold

**Status:** accepted (2026-12-15); revises [018](018-a-rule-has-checks.md),
[044](044-rules-and-domains-take-their-title-from-jcr-title.md) and
[040](040-the-form-of-a-rule-reads-rule-settings-checks.md); implemented (2026-12-16): 15 graded checks; emptying a
field verified on Jahia 8.2.2.9 (2026-12-16); merges 011 (2026-12-16)

## Decision

- **A measure is an issue.** A page over 1.5 MB or a reading ease below a limit is an issue of a numeric check,
  like any other issue. There is no separate kind of rule for facts or scores.
- **Two thresholds replace the severity and the setting.** A numeric check `<id>` has no severity property
  and no setting of its own. It holds two long properties, `<id>Minor` and `<id>Major`, such as
  `pageWeightMinor` and `pageWeightMajor`. An empty property turns its level off, and two empty properties
  turn the check off. The id of the check stays `<id>`, the code of its messages.
- **The inspector declares the direction.** A check is `max`, when a value over a threshold is the problem,
  such as the weight of a page, or `min`, when a value under it is, such as the reading ease
  ([019](019-a-rule-type-is-a-node-type-and-an-inspector.md)). An issue of a numeric check measures one integer,
  and stores it in its data as `value`: `totalBytes`, `score` or `length` become `value`, and its message reads
  `{value}`. The data no longer stores the threshold, `max` or `min`.
- **The severity is read from the measure.** When someone reads an issue, its measure is compared with the
  thresholds of the rule as it is then ([018](018-a-rule-has-checks.md), [022](022-the-api-rates-what-the-core-stored.md)):
  past the major threshold, the issue is major; past the minor threshold only, it is minor; past neither, it is
  hidden.
  - Any pair of thresholds is accepted. A value past both is major, so a major threshold stricter than the
    minor one leaves the minor one unused. The description of the field says so.
  - An audit reports a value past the stricter threshold that is set, the one that a value passes first. A threshold made more lenient
    shows on the stored issues at once. A stricter one needs a new audit
    ([016](016-issues-are-relevant-until-their-inputs-change.md)).
  - A message prints the threshold that the issue passed, filled in when the issue is read, not stored with it.
- **The Pages table counts in SQL.** An issue of a graded check also stores its measure in an integer column of
  the issue table. The count of the Pages table sorts each such issue into major, minor or hidden in SQL, with one
  `CASE` branch per graded check, and groups as before. The rule uuids, check ids and thresholds are written in the
  query as literals, not bind parameters, so the number of graded checks meets no parameter limit. Reading every
  issue with its data instead was declined (2026-12-15): its cost grows with the issues of a site.
- **Sizes are KB.** A size is measured, stored, sent and shown in KB of 1,024 bytes, rounded to the nearest
  KB where the bytes are measured. No code converts a unit after that.
- **The form is filled in with the defaults.** A threshold keeps `= <default> autocreated` in the CND, with the
  value that Jahia ships ([063](063-jahia-ships-one-rule-per-rule-type.md)). A level that is off by default has
  no default. `RuleLoader.settings` no longer fills the defaults of the type under the thresholds: a property
  that a contributor empties stays empty, and its level stays off, as a missing check property means disabled
  ([018](018-a-rule-has-checks.md)).
- **A save refuses a negative threshold,** by a range constraint in the CND, `< '[0,)'`.
- **The browser holds no threshold logic.** For each numeric check that is on, the foreign audit sends one
  threshold, the stricter one. The browser reports a value past it, and the server
  checks the issue when it receives it, as now. `ContentGovernanceCheck` loses its field `severity`, which the
  panel reads nowhere. The severity of an issue stays computed on the server.
- **A group shows its worst issue.** The issues of one numeric check can be minor and major on one page, such
  as two heavy scripts. A group of the panel takes the severity of its worst issue: `groupIssues.ts` sorts the
  issues of a group by severity before it reads the first one.
- **The form shows a check as one fieldset** of its two thresholds, in the section Checks. `dev/rule-forms.mjs`
  pairs `<id>Minor` and `<id>Major`. The check keeps its label, `contentgovernance_<type>.<id>`, and each
  threshold gets a label with its unit.

The numeric checks of the first v2 release, 15 in all:

| Rule         | Check                                                                        | Direction |
| ------------ | ---------------------------------------------------------------------------- | --------- |
| Ecodesign    | `pageWeight`, `requests`, `thirdParty`, `domSize`, `heavyAssets`, `webFonts` | max       |
| Readability  | `flesch`, `thinContent`                                                      | min       |
| Readability  | `longParagraphs`, `longSentences`, `headingOutline`                          | max       |
| SEO metadata | `titleTooShort`, `descriptionTooShort`                                       | min       |
| SEO metadata | `titleTooLong`, `descriptionTooLong`                                         | max       |

The other checks keep their severity. `checkExternalLinks` of Links stays a boolean setting.

Verified on Jahia 8.2.2.9 (2026-12-16): Content Editor removes the property of an emptied field, the
reopened form shows it empty, and the next audit reports no issue at that level. Emptying `titleTooShortMinor`
of the SEO group, with `titleTooShortMajor` empty by default, took the title issue off the home page of
Digitall.

## The original

v1 measure rules always pass and carry values (`readability.statistics`, `seo.tags`, `ecodesign.webVitals`). A
rule's `view` (card, fact, score) and `valueLabels` decide how the v1 panel shows them. The layout also holds
`view.*` entries, which are displays rather than rules.

In v2 before this log, a measure was an issue of a check that was minor by default. A numeric check holds a
severity and one setting, such as `pageWeight` and `maxBytes`. Two levels need two rules of the same type: Digitall
has an Ecodesign rule that is minor past 1.5 MB and another one that is major past 5 MB. A page past 5 MB gets two
issues for one measure, one minor and one major, and the panel cannot tell the two rules apart. A threshold of
bytes is a count of bytes, such as 1048576 for 1 MB.

## Why

A contributor thinks of a measure in levels: a page is a bit too heavy, or much too heavy. Two thresholds on one
check say it in one rule and one issue. Reading the severity from the measure keeps what
[018](018-a-rule-has-checks.md) gives a severity: a more lenient threshold needs no new audit. One issue model for
everything keeps the inspectors, the store and the panel simple.
