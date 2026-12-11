# 040 — The form of a rule reads Rule, Settings, Checks, and every field explains itself

**Status:** accepted (2026-12-10), verified in Content Editor on jContent 3.8.2; revised by [055](055-the-title-of-a-rule-says-what-to-do.md): no
`advice` field; revised by [058](058-a-system-rule-names-the-sites-it-skips.md): the field `excludedSites`

## Decision

**The layout.** Content Editor shows every rule type in three sections, in this order:

1. **Rule**, the `content` section relabelled: a fieldset "What contributors read" with `label` and
   `advice` (since [055](055-the-title-of-a-rule-says-what-to-do.md), `jcr:title` only, whose description says how to write it), then a
   fieldset "Where the rule applies" with `sites`, whose description states the rules of
   [029](029-rules-live-in-the-content-folders-of-each-site.md) and that the folder of a rule is its domain.
   Since [058](058-a-system-rule-names-the-sites-it-skips.md), the field is `excludedSites`, "Excluded sites".
2. **Settings**: the settings of the rule type, such as `pattern` or `maxBytes`, in the order of the CND.
3. **Checks**: one choice list per check. Its fieldset description states what major, minor and disabled
   mean ([010](010-severity-never-blocks.md), [018](018-a-rule-has-checks.md)).

The sections of Jahia (classification and metadata, layout, options) follow, closed.

Settings come before checks: the settings say what the rule inspects, and the checks how much each problem
matters. The list of checks of the axe rule type is long, and at the end it hides nothing.

**The axe checks** are split into one section per WCAG level, from the tags of each axe-core rule:
"Checks: WCAG level A", "AA", "AAA" and "best practices", which holds the rules with no WCAG level. Inside
a section, one fieldset per axe-core category, such as "Forms" or "Text alternatives". The A and AA sections
open expanded, the usual target of a site; AAA and best practices open closed. Sections can be closed one by
one, and fieldsets cannot, so the level, which a site policy names, is the section.

**The files.** The generic form `META-INF/jahia-content-editor-forms/forms/contentgovernance_rule.json`
declares the sections, their labels and the Rule fields once, for every rule type. Each rule type gets a form
of its own, which only moves its properties into the fieldsets `contentGovernanceSettings` and
`contentGovernanceChecks`. `dev/rule-forms.mjs` writes these per-type forms from `definitions.cnd`: a
property whose choice list is `contentGovernanceSeverity` is a check, any other is a setting
([019](019-a-rule-type-is-a-node-type-and-an-inspector.md)). It also writes the labels of the axe checks, and
removes the form of a rule type that the CND no longer declares. Run it after each change to the rule types.
A rule type with no form of its own still works: its properties stay in the `content` section, in the order
of the CND.

**The hints**, all in English and in French ([015](015-every-text-is-translated.md)), in the resource bundle
of the module, `resources/content-governance*.properties`, with the keys of Jahia:

- The label of each rule type and of the category `contentgovernancemix:rules`, which the menu "New content"
  shows, and a description per type, `<type>_description`.
- The label of every property, and a tooltip, `<type>.<property>.ui.tooltip`, which Content Editor 3.8 shows
  under the label. A tooltip gives an example for each value that a contributor types: a pattern such as
  `(?i)\bclick here\b` and the flags that RE2/J accepts ([023](023-regexp-rules-run-in-linear-time.md)), node
  types such as `jnt:bigText`, properties such as `jcr:title`, a limit such as 160 characters, which is the
  default value of the setting when it has one.
- The label of an axe check is the help text of its axe-core rule, in English or in French from the locales
  of axe-core, and its tooltip is the description and the id of the axe-core rule. The panel shows the same
  labels ([036](036-a-check-is-labelled-by-the-property-of-its-rule-type.md)).
- The choice list of severities reads "Major: must be fixed", "Minor: nice to fix" and "Disabled: does not
  run", so each of the 100 choice lists of an axe rule says what it does, with no fieldset description.
- `sites` is a choice list of the sites ([029](029-rules-live-in-the-content-folders-of-each-site.md)).
  Since [058](058-a-system-rule-names-the-sites-it-skips.md), `excludedSites` is, and its tooltip says that a system rule
  applies to every site except the sites listed, and a site rule to its own site only.

## The original

v1 has no form overrides. Its resource bundle gives every property of `ccs:contentRule` a tooltip, in four
languages, and the form shows the fields of every check type, switched by `jmix:dynamicFieldset` mixins.

## Why

A contributor writes a rule from the form alone: the brief asks that contributing a simple rule is easy
(constraint 3), and the form is the only place where they meet the names of the CND. Before, the form showed
`regexpRule`, `match` or `nodeTypes` in the order of the CND, the common fields last, and nothing said what a
severity does.

Content Editor 3.8 has no placeholder for a text field, a field condition on the site, or a section
description: the tooltip under a label carries the examples, and the fieldset descriptions carry the rest.
Moving a field in a form override needs its name, so a form cannot be generic for properties that it does
not know. A script that reads the CND keeps the forms in step with the rule types that another agent or
module adds, with no runtime code.

Declined:

- **One section per axe-core category.** About 13 sections of 1 to 25 checks, with no tie to the level of
  WCAG that a site targets.
- **The CND `itemtype` of each property**, which Content Editor uses as its section. It would place the
  fields with no form override, but the fieldsets would keep the name of the node type, and each rule type
  would repeat it on every property.

Open:

- A check cannot take the name of a property of `contentgovernance:rule`: a check `label`, from the axe-core
  rule `label`, replaced the label of the rule by a choice list of severities, and is now `fieldLabel`.
  `dev/rule-forms.mjs` leaves such a check out and warns; the CND does not refuse it.
- `nodeTypes` of the regexp rule type could be a choice list of the content types, through the `nodetypes`
  initializer of Jahia, so that a contributor picks a type instead of typing it.
- Content Editor reads the labels in the language of the interface, and the system site has its own
  languages for `label` and `advice` ([015](015-every-text-is-translated.md)). Since [055](055-the-title-of-a-rule-says-what-to-do.md), no
  `advice`.
