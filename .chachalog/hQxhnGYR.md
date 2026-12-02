---
# Allowed version bumps: patch, minor, major
content-governance: major
---

Changed the form of a content rule to show only the fields of its kind: Code, Pattern or AI.

- Every rule shows its name, its switch, its severity, Blocking, Fixed by, its advice, its finding title and its sites. Its id and its check type turn read-only once the rule exists.
- A code rule shows its check, read-only. It shows its unit and its limits only when it measures a value, such as the length of a title.
- An AI rule labels its advice **Prompt**, and shows its passing score and how the panel shows its result. Its value labels show only when the panel shows scores.
- The form hides the fields that the module sets, such as where and when the rule runs, and the subdomain of a rule of the tree of the system site.
- An AI rule that states no trigger, such as a rule that an administrator adds, runs only on demand.

An instance that runs a 2.0.0 snapshot installs this version once with `ignoreChecks`, because the definition of a content rule changes. At the first start, each rule that holds limits or value labels shows them again.
