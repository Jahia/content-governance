# 044 — Groups and domains take their title from `jcr:title`, and a check its label from its property

**Status:** accepted (2026-12-10); revised by [055](055-the-title-of-a-rule-says-what-to-do.md): a group has no
advice; by [066](066-groups-of-checks-live-in-a-tree-of-module-types.md): a domain is a `contentgovernance:domain`;
merges 036 (2026-12-16)

## Decision

**Titles.**

- **The title of a group is `jcr:title`.** `contentgovernance:checkGroup` extends `mix:title`, whose `jcr:title` is
  translatable. jContent shows the title in its lists, its tree, its search and its pickers, which read the display
  name of a node: "Readability" in place of `readability`.
- **The title of a domain is the `jcr:title` of its node.** `contentgovernance:domain` extends `mix:title` too:
  "Accessibility" in place of `accessibility` ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)).
- The API reads the title of a group in the interface language, then in English, then its node name as words. It
  returns the title of a domain with the same fallback
  ([045](045-the-api-rates-and-the-browser-presents.md)).
- The form of every group shows the field `jcr:title` first, labelled "Title", with its own tooltip through the
  `labelKey` and `descriptionKey` of the form: the declaring type of `jcr:title` is `mix:title`, so its label comes
  from Jahia otherwise.
- **The name of a group type is short**, such as "Readability" or "WCAG A", so that the Type column of jContent
  shows it whole. The description of each type keeps the long text.

**Labels.**

- **The label of a check is the label of its property** on the group type, in the interface language. Content
  Editor shows the same label in the form of the group, so a contributor reads one name for a check in the form
  and in the issues. The API returns it as `ContentGovernanceCheck.label`, so a group type that another module adds
  shows its labels with no change to content governance (constraint 8).
- The labels come from the resource bundle of the module that declares the group type, with the keys of Jahia:
  `contentgovernance_readability.flesch`. A numeric check holds no property of its own, so the bundle keeps its
  label under its id, with the same key ([064](064-a-numeric-check-holds-a-minor-and-a-major-threshold.md)).
  Jahia returns the name of the property when no bundle labels it, so the UI then shows the id as words:
  `image-alt` reads "Image alt".
- The label of a content is its `displayName` in the content language, and the label of a field is the label of
  the property definition, read from the content in the interface language. A property that the content does not
  hold, such as an empty `jcr:description`, shows its name as words.
- **The French resource bundle is in ASCII.** Jahia reads the resource bundle of a module as ISO-8859-1, and
  showed "MÃ©tadonnÃ©es SEO" for the UTF-8 file. Every character beyond ASCII is a `\uXXXX` escape, and
  `dev/group-forms.mjs` writes the bundles that way. `GroupTypesTest` checks it.

Declined:

- **Keeping a `label` property next to `jcr:title`.** Two titles for one group would differ, and jContent reads
  only `jcr:title`.
- **A label of a check in the bundle of the inspector**, next to its messages
  ([015](015-every-text-is-translated.md)). It needs a new method in the core API, and it gives a check a second
  name, different from the one in the form of the group.
- **Labels of the checks in the locales of the UI.** They would list the checks of one module, and miss the checks
  of a group type that another module adds.

## The original

A v1 rule holds `label`, `advice` and `title` as translatable properties, and its folders have system names only.
jContent shows the system names of the folders and of the rules. A check of v1 is a rule, so the label of the
rule is the label of the check.

The first version of v2 gave a rule its own `label` property and its domain folder a system name, and showed the
id of each check, such as `tooShort`. Removing `label` was a major change of the definitions, which Jahia refuses
on a running server: the lab unregistered the node types of the module before the deployment.

## Why

The developer read raw system names in jContent: `accessibility`, `rich-text`, and a Type column cut to
"Rich text accessibility …". `jcr:title` is where Jahia looks for the title of any node, so one property serves
jContent, the panel and the site view, in every language (constraint 15 of `prompt.md`). A check is a property of
its group type, so Jahia already knows where its label lives and how to translate it, and a contributor cannot
read an id such as `tooShort`.
