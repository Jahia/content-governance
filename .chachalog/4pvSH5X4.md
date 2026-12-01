---
# Allowed version bumps: patch, minor, major
content-governance: major
---

Only a code rule names a check now: the AI engine of a module checks the AI rules, and the pattern engine checks the pattern rules.

The check type of a rule decides what checks it:

- **AI**: the rule stores a prompt and a passing score. The AI engine that ai-assistant registers checks
  every AI rule of a page, and decides how many model calls it makes. With no AI engine, an AI rule is
  inactive and names ai-assistant. A rule that the engine cannot evaluate gets no result, and never passes.
- **Pattern**: the pattern engine of Content Governance checks the rule. The check id `pattern` goes away.
- **Code**: the rule names its check in `evaluator`, which jContent labels **Check**.

`evaluator` moves from `ccs:contentRule` to the mixin `ccsmix:codeCheck`. When the module starts on the
processing server, it removes the evaluator of each pattern and AI rule, in the edit and the live
workspace. A rule that nobody changed still gets the new shipped values. The GraphQL field
`contentRules` gives the new field `checkType`, and `evaluator` is null on a pattern or AI rule.

The package `org.jahia.community.contentgovernance.check.spi` 1.4.0 adds the interface `AiRuleEngine`, which
ai-assistant implements. Install ai-assistant of the same release.
