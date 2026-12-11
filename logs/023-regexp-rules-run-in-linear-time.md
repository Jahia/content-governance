# 023 — Regexp rules run in linear time, and their pattern is checked on save

**Status:** accepted (2026-12-09), verified on Jahia 8.2.2.9; Content Editor not verified

## Decision

- The regexp inspector compiles and matches with RE2/J (`com.google.re2j:re2j`), not with
  `java.util.regex`. RE2/J matches in a time linear in the text, whatever pattern a contributor writes.
- When a contributor saves a regexp rule, Jahia refuses a pattern that RE2/J cannot compile, with the error
  of RE2/J on the `pattern` field. A DS component publishes a `JCRNodeValidatorDefinition` for
  `contentgovernance:regexpRule`, which the OSGi registry of Jahia adds to the validators that run on each
  save. It overrides `getValidators()`, because that registry gives the definition no module.
- A pattern holds its own flags: `(?i)` ignores case, `(?s)` lets `.` match a line break, `(?m)` makes `^`
  and `$` match at each line, `(?U)` makes quantifiers lazy, and `(?i:…)` applies a flag to a group. A rule has
  no field for flags.
- A rule can no longer use backreferences (`\1`), lookahead or lookbehind (`(?=`, `(?!`, `(?<=`, `(?<!`),
  `(?x)`, or a repeat count above 1000. The `mustMatch` setting ([018](018-a-rule-has-checks.md)) covers the
  usual reason for a lookahead, which is to require a text.
- RE2/J 1.9, and not an earlier version: 1.9 fixes a heap exhaustion at compile time on nested counted
  repetitions and an infinite loop on some `(?i)` patterns, which a pattern that a contributor writes can
  trigger. The bundle embeds RE2/J and leaves out its `jspecify` dependency, which only annotates its API.
  RE2/J is under the Go license, a BSD 3-clause license in Apache Category A. The pull request names it for
  the review of a tech lead.

Measured on 2026-12-09:

|                                                  | `java.util.regex`                   | RE2/J  |
| ------------------------------------------------ | ----------------------------------- | ------ |
| `(.*a){31}` on 30 characters                     | 20 s                                | 5 ms   |
| `(.*a){31}` on 100,000 characters                | stopped after 70 s at 34 characters | 85 ms  |
| The pattern of the seeded rule on 4.8 MB of text | 32 ms                               | 163 ms |

The regexp inspector costs a few milliseconds per main resource on Digitall and Luxe: 2 ms for the 39 content
nodes of the home page of Digitall with 10 rules. It does not need to run in parallel. The content is read
through one JCR session, which is not thread-safe, and two audits already run at once
([021](021-the-halves-of-an-audit-meet-in-the-store.md)).

Open:

- A rule saved before this change can hold a pattern that RE2/J refuses. The inspector logs a warning and
  skips it, and the server runner counts it as a rule that ran: its issues are erased, which is the false pass
  that [020](020-a-rule-that-cannot-run-keeps-its-issues.md) forbids. A server inspector cannot report one of
  its rules as failed yet.
- On Jahia 8.2.2.9, a save of `(\w+)\s\1` or `a{2000}` fails with a `PropertyConstraintViolationException` on
  `pattern` and the error of RE2/J, and the seeded rule saves. Whether Content Editor shows the error on the
  field was not verified.

## The original

How v1 runs a pattern that a contributor writes was not verified.

## Why

A contributor writes the pattern, and some patterns make `java.util.regex` backtrack for minutes on a short
text. A match cannot be interrupted, so two such rules would hold both threads of the server audits, and
every main resource audit would wait. Checking patterns for slowness is not reliable; an engine that cannot
be slow is. The check on save tells the contributor at once, instead of a warning in the log of the server.
