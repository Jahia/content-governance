# 006 — An upgrade adds new rules and never changes existing ones

**Status:** principle accepted (2026-12-04), implementation details open

## Decision

A module that ships rules writes each rule once. A new version adds the rules it ships for the first time,
and never changes, moves or recreates a rule that already exists or that a contributor deleted.

Proposed mechanism, to discuss:

- A ledger of the rule ids already seeded, kept on the root folder of the rules.
- A shipped rule id missing from the ledger is created, then added to the ledger. A rule a contributor
  deleted stays deleted.
- A new rule goes to the folder of its domain, found wherever a contributor moved it. When that folder is
  gone, the rule lands in an inbox folder.
- Jahia never fixes a shipped rule in place. A fix ships as a new rule id, and the old rule gets a
  "superseded" notice.

## The original

The seeder keeps a fingerprint of the values it wrote (`seedDigest`) and applies a three-way rule
([content-governance#79](https://github.com/Jahia/content-governance/issues/79)):

- A node nobody changed takes the new values and the new place.
- A changed node keeps its values and gets the properties it lacks.
- A deleted node comes back at the next start, so deleting it resets the rule.
- A rule the module no longer ships is removed, or kept with `retired` set when someone changed it.

## Why

Constraint 4 of the brief. Contributors adapt Jahia's rules to their needs, and an upgrade must not undo
that work.
