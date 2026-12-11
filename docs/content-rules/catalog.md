# The catalog of content rules

The checks of Page quality, of GEO readiness and of the editorial frame apply content rules. Each
rule is a content node with one id and one value. Example: the rule `seo.title` accepts a title of 30
to 60 characters. The SEO tab reports a title under this rule, and the GEO score counts it.

The rules that the modules ship live once, in a tree of the system site that every site reads. Each
site arranges this tree with its own layout: the order of the tabs, the place of each rule, and what
the site switches off.

## What a rule holds

A rule is a node of type `ccs:contentRule`, and the module, a site or an import writes it with these
properties. jContent shows a label for each property, such as **Check** for `evaluator`.

| Property | What it means |
|---|---|
| `ruleId` | The name of the rule, such as `seo.title`. Each finding of the rule shows it. One rule of a site has it. |
| `checkType` | The check type of the rule: `PATTERN`, `AI` or `CODE`. jContent labels it **Check type**. It decides what checks the rule, as the table under this one shows, and it picks the fields of the rule, as the section [The fields of each check type](#the-fields-of-each-check-type) shows. |
| `evaluator` | The check of a rule of the check type `CODE`. jContent labels it **Check**. A rule of another check type names no check. |
| `subdomain` | The id of the subdomain of a rule outside the tree, such as `writing`. The findings of the rule show in it. [Domains and subdomains](#domains-and-subdomains) lists the subdomains. A rule of the tree takes the subdomain of its parent node, and has no value here. A rule with no subdomain takes the subdomain of the part of its id before the first dot, when a module declares it. Else a rule of the check type `PATTERN` takes `terms`. A rule whose subdomain nobody declares never runs. |
| `sites` | The keys of the sites where the rule is on by default, or `*` for all sites, the default. jContent shows `*` as "All sites". The layout of a site wins over it. |
| `severity` | `critical`, `serious`, `moderate` or `minor`. |
| `blocking` | A finding of a blocking rule stops the publication of the content. |
| `enabled` | On or off by default. A rule that is off reports nothing, on each site whose layout does not place it: the layout of a site wins over this switch. |
| `fixer` | The role of the person who fixes a finding: `editor`, `developer` or `administrator`. Example: `geo.reachable`, a crawler that gets a 403, names an administrator. |
| `title` | The title of a finding, one text per language, with one line per plural form, such as `one: {{count}} image has no text alternative` and `other: {{count}} images have no text alternative`. It takes the values `{{count}}` (the findings of the rule), `{{value}}` (what the first finding measured or matched), `{{min}}` and `{{max}}`. |
| `label` | A neutral name of what the rule checks, one text per language, such as "Title length". GEO readiness shows it on each check. |
| `advice` | What to do about a finding, one text per language. For a rule of the check type `AI`, the prompt that the model reads. |
| `unit`, `minimum`, `maximum` | The limits of a rule of the check `threshold`, in its unit, on the mixin `ccsmix:codeLimits`. For a rule of the check type `AI`, `minimum` is the passing score, from 0 to 100. |
| `kind`, `pattern`, `matchMode`, `replacement`, `ruleLanguage` | The pattern of a rule of the check type `PATTERN`: a forbidden term, a term to replace, a mandatory mention or a style pattern. A term ignores case and accents, a `*` at its end matches the rest of the word, and a `*` at its start lets it end another word. A regular expression ignores case, unless it starts with `(?-i)`. |
| `patternForms`, `replacementForms` | The other forms of the term and of the replacement, such as the plurals "access tokens" and "jetons d'accès". |
| `patternLanguage` | For a glossary term to translate, the language of the term, such as `en` for "access token" in a rule of `fr`. `frame.check` on a translation then reports a missing replacement. |
| `wrongExamples`, `rightExamples`, `owner`, `decidedOn`, `validFrom`, `validUntil` | The examples, the decision and the dates of a writing rule. |
| `runtime` | Where the check of the rule runs: `browser` for a check that the drawer runs on the preview of the page, else `server`. Empty: `server`. The server never runs a rule of the browser, never blocks a publication on it, and shows it as active. |
| `trigger` | When the rule runs. With `manual`, the rule runs only when an editor clicks Run in the section of its subdomain. Use it for a rule that calls a model. Empty: `manual` for a rule of the check type `AI`, else `auto`, in every audit. The form of a rule has no field for it. [Rules that run on demand](#rules-that-run-on-demand) states the run. |
| `view` | How the drawer shows the result of a rule of the check type `AI` or `CODE`: `card`, `fact` or `score`. Empty: `card`. [How the drawer shows a result](#how-the-drawer-shows-a-result) states each view. |
| `valueLabels` | The label of each value of the result of a rule of the check type `AI` or `CODE`, one text per language, such as `words: Words`. A view `fact` or `score` shows it beside each value. An AI rule holds it on the mixin `ccsmix:scoreLabels`. |
| `retired` | Set by the module on a rule that an administrator changed and that its module no longer ships. |

| Check type | The rule stores | What checks the rule |
|---|---|---|
| `PATTERN` | A term, a match mode and a replacement. | The pattern engine of content-governance, with no model. `frame.check` reports each match. |
| `AI` | A prompt, its `advice`, and a passing score, its `minimum`. | The AI engine that a module registers, such as ai-assistant. The engine decides how many model calls it makes for the rules of one page. |
| `CODE` | The id of a check, its `evaluator`, and its limits. | The check that a module registers with that id. |

The checks of the rules of the check type `CODE`:

| Check (`evaluator`) | What it checks |
|---|---|
| `threshold` | A measured value against `minimum` and `maximum`. Example: `seo.title` measures the length of the title. |
| `presence` | Something that the rule names is present. |
| Any other value | The id of a check that a module registers. A built-in rule with no limit names a check of its own id, such as `seo.indexable`. |

Content-governance registers `threshold`, `presence` and the check of each of its own rules, as the
section [How a module adds a check](#how-a-module-adds-a-check) shows. A rule whose check no started
module registers is inactive and never runs. With no AI engine, an AI rule is inactive too. Example:
an AI rule on a server without ai-assistant shows `active: false`, `missingCheck: null` and
`needs: "ai-assistant"` in the GraphQL field `contentRules`.

When the AI engine cannot evaluate an AI rule, such as with no model configured or without the
permission, the rule gets no result. It never passes.

### The fields of each check type

The check type of a rule picks the fields that the rule holds. Each check type keeps its fields on a
mixin, and the other properties are on every rule:

| Check type | Mixin | Fields | Example |
|---|---|---|---|
| `PATTERN` | `ccsmix:patternCheck`; `ccsmix:patternReplacement` for `replacement` and `replacementForms`; `ccsmix:patternForms` for `patternForms`; `ccsmix:patternExamples` for `wrongExamples` and `rightExamples`; `ccsmix:patternDecision` for `owner`, `decidedOn`, `validFrom` and `validUntil` | `kind`, `pattern`, `matchMode`, `ruleLanguage`, `patternLanguage`, and the fields of its groups | A term rule, such as `brand.seamless`. |
| `AI` | `ccsmix:aiCheck`, and `ccsmix:scoreLabels` for `valueLabels` | `minimum`, the passing score, `view` and `valueLabels` | `ai.voice`, whose advice is the prompt. |
| `CODE` | `ccsmix:codeCheck`, and `ccsmix:codeLimits` for `unit`, `minimum` and `maximum` | `evaluator`, `view`, `valueLabels`, `unit`, `minimum` and `maximum` | `seo.title`, of the check `threshold`. |

A module that writes a rule node with the API sets `checkType` and adds the mixin of the check type.
It adds the mixin first, because the repository refuses a field whose mixin the node lacks. It adds the
mixin of a group before a field of the group: `ccsmix:codeLimits` before a limit of a code rule,
`ccsmix:scoreLabels` before the value labels of an AI rule, and the mixin of a group of a pattern rule,
such as `ccsmix:patternReplacement` before a replacement. The seeder does the same for the rules of a
module.

Version 2.0.0 moved `evaluator` to the mixin of the check type `CODE`. When the module starts on the
processing server, it removes the evaluator that an older version wrote on each rule of the check type
`PATTERN` or `AI`, such as `pattern` or `aiReview`, in the edit and the live workspace. Version 2.0.0
also moved `unit`, `minimum` and `maximum` of a code rule to `ccsmix:codeLimits`, the replacement, the
other forms, the examples and the decision of a pattern rule to the mixins of their groups, and `view` and
`valueLabels` off `ccs:contentRule`. At the same start, each rule node that holds a field of a group takes
the mixin of the group, and its values show again.

### The form of a rule

In jContent, the form of a rule shows the fields of its check type only. Each check type is a
`jmix:dynamicFieldset`, and the value of **Check type** adds its mixin to a new rule. Every rule shows
**Name**, **On**, **Severity**, **Blocking**, **Fixed by**, **Advice**, **Finding title** and **Sites**.
**Rule** and **Check type** turn read-only once the rule exists.

| Check type | The form adds | Example |
|---|---|---|
| `CODE` | **Check**, read-only. **Unit**, **Minimum** and **Maximum**, only on a rule that has a limit. | The form of `axe.image-alt` shows no limit, and the form of `seo.title` shows its unit and its limits. |
| `PATTERN` | **What to find**, **Term**, **Match** and **Language**. **Replacement** and **Other forms of the replacement** show only for a term to replace. Three switches, off by default, show **Other forms**, **Examples** and **Decision record**. | The form of a forbidden term shows its term and three switches. |
| `AI` | **Passing score** and **Shown as**. **Advice** takes the label **Prompt**. **Value labels** shows only when **Shown as** is **Scores**. | The form of `ai.voice` shows its prompt and its passing score. |

The form hides the fields whose value code sets: **Runs in** (`runtime`), **Runs** (`trigger`),
**Imported from** (`source`), **No longer shipped** (`retired`), and **Shown as** and **Value labels**
of a code rule. **Subdomain** shows only on a rule outside the tree. A rule of the tree holds the mark
`ccsmix:treeRule`, which the module adds when it writes the rule and when it starts.

The forms under `META-INF/jahia-content-editor-forms/forms` make these changes. jContent applies them only on a
site that installs the module, so the module installs itself on the system site, which holds the tree. Each one applies to a
rule that holds its mixin, so the form of a new rule keeps **Rule** and **Check type** editable. The forms of
the check types AI and CODE hide the switches of the pattern groups. A group of a pattern rule is a plain mixin
that extends `ccs:contentRule`, because jContent shows no switch for a `jmix:dynamicFieldset`.

## Where the rules live

```text
/sites/systemsite/contents/content-governance/    the tree, which every site reads
    quality/                                      a domain
        health/                                   a subdomain of the domain
            health.placeholderText                a rule of the subdomain
        ...
    geo/
        seo/
            seo.title                             ruleId, evaluator, sites, severity, minimum, maximum, advice...
/sites/<site>/contents/content-governance/        the layout of the site, in the property layout
    ai-assistant/rules/, ai-assistant/glossary/   the rules that the site adds, with ai-assistant
```

The checks read the rule nodes of the system site and of the site, wherever they are. A rule node of
the tree takes the subdomain of its parent node. A rule node elsewhere names its subdomain in the
property `subdomain`, such as the writing rules that the frame import of ai-assistant writes.

## How a module ships rules

A module names a folder of its bundle in the manifest header `Jahia-Content-Rules`. Each `.md` file
of that folder is one rule. This module ships its rules in `src/main/resources/content-rules`:

```xml
<Jahia-Content-Rules>content-rules</Jahia-Content-Rules>
```

```markdown
---
id: seo.title
evaluator: threshold
checkType: CODE
subdomain: seo
severity: serious
fixer: editor
unit: characters
minimum: 30
maximum: 60
---
Give the page a title, with the main subject first, inside the length range.
```

The frontmatter holds the properties of the node, with `id` for `ruleId`, one id for `subdomain`,
and a list for `sites`. The body is the advice in English. The module skips a file with a warning
in the log when the file has one of these defects:

- An unknown key. The key `domain` and the key `subdomains` of a snapshot before 2.0.0 are unknown
  keys.
- A rule of the check type `CODE` with no evaluator, or an unknown severity.
- No check type, or a key of another check type. Example: a file of the check type `CODE` with a
  `pattern`, or a file of the check type `AI` with an `evaluator`.
- No subdomain, a list of subdomains, or a subdomain that no started module declares.

The texts of a rule take a map of languages. The drawer shows them in the language of the
interface of the editor, and in English when the rule has none in that language. The key
`valueLabels` takes a map of value keys in each language, and a language with no label for a key
takes the English label:

```markdown
label:
  en: "Text alternatives of images"
  fr: "Alternatives textuelles des images"
title:
  en:
    one: "{{count}} image has no text alternative"
    other: "{{count}} images have no text alternative"
  fr:
    one: "{{count}} image sans alternative textuelle"
    other: "{{count}} images sans alternative textuelle"
advice:
  fr: "Donnez à chaque image un attribut alt : une description, ou une valeur vide pour une image décorative."
valueLabels:
  en:
    words: "Words"
    minutes: "Reading time"
  fr:
    words: "Mots"
```

The module writes only the English texts on the node. An administrator translates a text on the
node, and this translation replaces the one of the file in that language.

The module writes the rules of each module once, in the tree of the system site, under the node of
their subdomain. The seeder runs on the processing server when a module that ships rules starts. A
rule of a subdomain that the tree does not hold yet waits. The seeder writes it when the module that
declares the subdomain starts.

### How the drawer shows a result

The key `view` of a rule picks the [result pattern](../result-patterns.md) of its result. The view works
for a check of the server and a check of the browser, of content-governance and of another module.

| View | What the section of the subdomain shows |
|---|---|
| `card` | A `ResultCard` when the rule fails, with its title, its advice and its findings. The default. |
| `fact` | A `FactBlock` with the title of the rule and one row per value of the result. A row takes its label from `valueLabels`, else the key of the value. The rule shows a card too when it fails. |
| `score` | A `ScoreBlock` with one tile per value of the result, labelled as for `fact`. A number inside `minimum` and `maximum` is `good`, and outside them `poor`. A rule with no limit gives no band. |

Example: the rule `acme.reading` has `view: fact`, and its labels name the values `words` and
`minutes`. Its check gives 640 words and 3 minutes, and the section shows the rows "Words 640" and
"Reading time 3".

A module adds a fixer to a finding in the drawer, which proposes what to write instead.
[Add a fixer of a finding](../drawer-entries.md#add-a-fixer-of-a-finding) states the registry entry. A
fixer chooses its findings with its function `appliesTo`. The key `fixer` of a rule still names the role of
the person who fixes a finding.

### Rules that run on demand

A rule with `trigger: manual` never runs in an audit, in a Compliance scan, in `checkText` or in
`frame.check`, and it never blocks a publication. The section of its subdomain shows the banner "Not
run yet" with Run, or the date of the last run and who ran it, with Run again. A click on Run runs every
rule on demand of the subdomain on the page and its language:

- The mutation `runManualRules(path, language, subdomain, browserResults)` renders the page as the
  editor, and runs the rules of the server.
- The drawer runs the rules of the browser on the preview first, and sends their results in
  `browserResults`. The server keeps the results of the rules on demand of the subdomain only.
- The server stores the run through `AuditHistoryService`, under the tab `manual:<subdomain>`. The run
  holds the result of each rule, as `{results: [{ruleId, passed, values, findings}]}`. The page keeps
  the last 10 runs of each subdomain.

The query `manualRuns(path, language, subdomain)` gives the stored runs, newest first, and the newest
carries its results. When the drawer opens, it shows the last run without a new run, and the failed
rules of that run count in the badge of the section. Both fields need a signed-in user who may open
jContent on the site and read the page. The site must keep the subdomain on.

Example: the rule `acme.tone` of the AI assistant has `trigger: manual` and `subdomain: writing`. The
Writing section shows "Not run yet", after the findings of the rules that ran. An editor clicks Run, and the model judges the page once. Every
editor of the site then sees the result, with the date and the name of the editor.

## How an administrator changes a rule

Open the node of the rule in jContent, on the system site, under **Content folders >
content-governance**, and change a property. The change applies to every site. Example: an
administrator sets the minimum of `seo.title` to 40. At the next run, the SEO tab of every site
reports a title of 35 characters under `seo.title`, with the range 40 to 60.

The change applies at the next check, with no publication, because the checks read the edit
workspace. A property that the node lacks keeps the value that the module ships.

To move a rule to another subdomain for every site, move its node under the node of that subdomain.
A node that an administrator deletes comes back with its shipped values when the module starts
again. Delete a node to reset its rule. Turn a rule off to stop it on every site that has no layout,
or whose layout does not name it. A site whose layout places the rule keeps it on, because the layout
of a site wins over the default switch.

A site cannot change the values of a rule. It arranges the rules and switches them on or off, as
[The layout of a site](#the-layout-of-a-site) states. A rule node of the site with the id of a rule of
the tree, or of a rule that a module ships, changes nothing.

## How a site adds a rule

Create a **Content rule** in jContent, under **Content folders > content-governance >
ai-assistant > rules** of the site. Give it a rule id, a check type, a severity, an advice and a
subdomain, and a check for a rule of the check type **Code**. For example, the rule `acme.tone` has
the check type **AI**, no check, and the severity `minor`. Its subdomain is `writing`, and its advice is "Write in a friendly tone."

The id is free. Name an existing subdomain, such as `writing` for `acme.tone`, so that the findings
of the rule have a tab. A term with no subdomain, such as `brand.seamless`, takes `terms`. A site
cannot add a domain or a subdomain. jContent refuses a rule whose id another rule of the site already
has: "The rule acme.tone already exists at /sites/...". It also refuses the id of a rule of the system
site, such as `seo.title`. A site does not change the values of a rule.

## How a new version of a module updates the rules

Each node that the module writes keeps a fingerprint of the values it wrote, in the hidden property
`seedDigest`. The fingerprint holds the subdomain of a rule and the domain of a subdomain. A node
whose values and place still match the fingerprint is a node that nobody changed.
[content-governance#79](https://github.com/Jahia/content-governance/issues/79) decided this rule.

| The rule in the new version | Nobody changed the node | An administrator changed or moved the node |
|---|---|---|
| New | The module adds it. | The module adds it. |
| Changed | The node takes the new values. | The node keeps its values, and gets the properties it lacks. |
| Moved to another subdomain | The node takes the new values, and moves under the new subdomain. | The node keeps its values and its place. |
| Moved to the browser | The node takes the new values. | The node keeps its values, gets the properties it lacks, and takes the check of the new version. |
| Gone | The module removes the node. | The node stays, with `retired` set. |

Example: version 2.0 moves `ecodesign.pageWeight` to the browser, with the evaluator
`ecodesign.pageWeight`. An administrator who raised its maximum keeps this maximum, and the
evaluator `threshold`, which no check of the browser has, becomes `ecodesign.pageWeight`.

The domains and the subdomains follow the same rule. A domain or a subdomain that its module no
longer ships stays, with `retired` set, while it holds another node.

A module that stops keeps its nodes in the tree. A check that the module registered goes with it,
so its rules show as inactive until the module starts again.

## The upgrade from an earlier version

Content-governance converts the rules of an earlier version once, when it starts:

- The folder `contents/content-insights/jahia` becomes `contents/content-insights/content-governance`.
  Its seeded rules then go with the other copies of the site, as the steps of version 2.0.0 below
  state.
- Each `efnt:writingRule` of the editorial frame becomes a `ccs:contentRule` in place, in the edit
  and the live workspace, with the same identifier. Its id is `writing.<node name>`, its subdomain is
  `writing`, and its check type is `PATTERN`. The severity `warning` becomes `moderate`, and
  `blocking` becomes `serious` with `blocking` set. A rule of the kind `style` is `minor`, so that it
  stays a soft rule. The justification of each language becomes the advice of that language. Every
  other value stays.

Version 2.0.0 gives each rule one subdomain, in the property `subdomain`. A snapshot before 2.0.0
held a domain in the property `domain`, or several subdomains in the property `subdomains`. When
content-governance starts on the processing server, before it writes the rules:

- A rule that the module ships takes the subdomain of its file. Example: `geo.fetched` held
  `domain: geo`, and takes `subdomain: geo.crawlers`. `seo.title` held `subdomains: [seo, geo.score]`,
  and takes `subdomain: seo`.
- Another rule takes its first subdomain, or its domain, and `compliance` becomes `terms`. When no
  module declares that subdomain, such as `geo` for a rule that a site wrote, the rule shows with its
  unknown subdomain. An administrator then picks one of the declared subdomains on the rule node.
- The properties `domain` and `subdomains` go.
- A rule that nobody changed keeps a fingerprint that says so.

Version 2.0.0 also writes the rules once, in the tree of the system site, and no longer in each
site. When content-governance starts on the processing server, after it converts the subdomains:

- It removes the copies of the shipped rules in each site, under
  `contents/content-insights/<module>/rules`. The log names the values of a copy that the site
  changed, because a site no longer changes the values of a rule. A rule that the site wrote there
  stays, and so do the rules of `contents/content-insights/site/rules`.
- It removes the folders `contents/content-insights/<module>/domains` and `subdomains` of the system
  site, and every domain or subdomain node that a site wrote. The log names the values of each node.
  A domain or a subdomain node that holds other nodes, such as rules, stays, and the log names
  it. The seeder then writes the tree.
- It removes each folder that holds nothing more.

Version 2.0.0 also moves the fields of each check type from `ccs:contentRule` to the mixin of that
type, and adds `checkType`. When content-governance starts on the processing server, before it
converts the subdomains:

- A rule with no `checkType` takes the check type of its check. The check `pattern` or no check gives
  `PATTERN`, `model` or `aiReview` gives `AI`, and any other check gives `CODE`. Example: `seo.title`,
  of the check `threshold`, takes `CODE`.
- The rule takes the mixin of its check type, which shows its fields again. A field of another check
  type stays in the repository, out of sight, and the log names it.
- A rule that nobody changed keeps a fingerprint that says so.

Version 2.0.0 also moves `evaluator` from `ccs:contentRule` to the mixin of the check type `CODE`: only a
code rule names a check. Right after it gives each rule a check type, content-governance removes the
evaluator of each rule of the check type `PATTERN` or `AI`, in the edit and the live workspace.
Example: `ai.voice` loses `aiReview`. A rule that nobody changed keeps a fingerprint that says so, and
the seeder then gives it the new shipped values.

No release before 2.0.0 holds the type `ccs:contentRule`, so a 1.x instance needs nothing. An
instance that runs a 2.0.0 snapshot refuses the new definition, which removes the properties
`subdomains` and `evaluator` of a rule. It also removes the properties `domain` and `order` of a subdomain. On such an instance, install 2.0.0
once with `ignoreChecks: true` on the `installOrUpgradeBundle` entry of the provisioning.

## Domains and subdomains

The drawer shows the findings in a hierarchy: drawer › panel › domain › subdomain › rule. A panel is
a screen of the drawer, such as the governance panel. A domain is a main tab of a panel, such as Page
quality, and a subdomain is a tab of a domain, such as SEO. Each rule belongs to one subdomain.

In the tree of the system site, a domain node holds its subdomain nodes, and a subdomain node holds
its rule nodes. The order of the child nodes is the order of the tabs. Example: an administrator
moves the node of the subdomain `seo` under the domain `quality`. The SEO tab then moves with all its
rules on every site, and no rule changes.

Content-governance ships this layout:

| Domain | Subdomains, in order |
|---|---|
| `quality` Page quality | `health` Jahia health, `links` Links, `accessibility` Accessibility, `vitals` Web Vitals, `ecodesign` Ecodesign |
| `geo` SEO & GEO | `geo.citations` AI citations, `seo` SEO, `geo.score` Score, `geo.content` Content, `geo.files` Site files, `geo.schema` Structured data, `geo.crawlers` Crawler access |
| `compliance` Compliance | `readability` Readability, `terms` Terms, `glossary` Glossary, `writing` Writing |

The GEO score counts rules of other subdomains. The subdomain `geo.score` names them in `counts`, for
a screen that lists them. Example: `seo.title` belongs to `seo`, and the GEO score counts it. The GEO
score keeps its own list in its code, so a change of `counts` does not change the score.

### What a domain and a subdomain hold

A domain is a node of type `ccs:contentDomain`, and a subdomain a node of type
`ccs:contentSubdomain`.

| Property | What it means |
|---|---|
| `domainId`, `subdomainId` | The id, such as `quality` or `seo`. The ids are flat and unique. A module prefixes its own, such as `acme.prices`. The name of the node is the id. |
| `panel` | The panel of a domain: `governance`, the default, or a panel of another module. |
| `enabled` | The default switch, on by default. Off, the item is off on every site whose layout does not place it, whatever its `sites`. The screen of the defaults writes it. |
| `sites` | The keys of the sites where it is on by default, or `*` for all sites, the default. The layout of a site wins over it. |
| `label`, `help` | The name of the tab and what it checks, one text per language. |
| `counts` | The ids of the rules of other subdomains that a subdomain counts, such as the rules of the GEO score. |
| `retired` | Set by the module on a node that an administrator changed and that its module no longer ships. |

### How a module ships domains and subdomains

A module ships them beside its rules, under the same manifest header. Each one is a Markdown file in
the subfolder `domains` or `subdomains` of the rule folder. The body is the help in English:

```markdown
---
id: acme.prices
domain: compliance
order: 50
label:
  en: "Prices"
  fr: "Prix"
help:
  fr: "Les prix que l'ERP donne."
---
The prices that the ERP gives.
```

The key `domain` names the domain of a subdomain. The key `order` places a new node among the nodes
that the modules ship: a lower order comes first. The seeder reads `order` only when it adds the
node, and an administrator can move the node afterwards.

A subdomain names a domain, and a rule names a subdomain, that the same module, content-governance or
another started module declares. Another file is skipped with a warning in the log.
When another module starts and declares domains or subdomains, content-governance reads the skipped
files again. Example: a rule of `acme-rules` names the subdomain `acme.prices` of `acme-subdomains`.
The rule applies once `acme-subdomains` starts, even when `acme-rules` started first.

The seeder keeps what an administrator changed or moved, as for the rules.

### The layout of a site

A site arranges the tree with its layout, the JSON of the property `layout` of its folder
`contents/content-governance`:

```json
{
  "domains": [
    {"id": "geo", "subdomains": [{"id": "seo", "rules": ["seo.title", "seo.metaDescription"]}]},
    {"id": "quality", "subdomains": [{"id": "links", "rules": ["links.broken", "seo.canonical"]}]}
  ],
  "off": ["vitals", "seo.indexable"]
}
```

The position in an array is the order, and the parent array is the place. In this example, `digitall`
shows SEO & GEO before Page quality, and reports `seo.canonical` in the Links tab. It switches off
the Web Vitals tab and the rule `seo.indexable`.

- The layout places an item that it names in an array. Such an item is on, unless `off` names it.
- An item that the layout does not name keeps its place in the tree, after the items that the layout
  places. It is on when its `sites` include the site. Example: a new version of a module ships a new
  rule. This rule shows in its subdomain on every site, also on a site that saved its layout before.
- `off` switches off an item, placed or not. A subdomain that is off switches off its rules, and a
  domain that is off switches off its subdomains.
- `off` also switches off a panel of the drawer, such as `governance` or `chat`, and a tab that another
  module adds to the governance panel, such as `aiAssistantReview`, or a part of it, such as
  `aiAssistantReview.summary`. A panel that is off switches off the domains that it shows.
- A layout that places no domain only switches items off. It keeps the order of the tree, and marks no
  item as new.
- A site with no layout shows the tree as it is.

A site administrator saves the layout in jContent > Additional > Rules & domains. The GraphQL mutation
`saveSiteLayout(siteKey, layout)` saves the layout of a site, and `resetSiteLayout(siteKey)` removes it.
Both need the permission `site-admin` on the site. The query `siteLayout(siteKey)` gives the layout that
a site saved. The field `siteSettings(siteKey)` gives in `disabled` every id that is off on the site:
the ids of `off`, and each domain and subdomain that is off by default or under an item that is off.

Before version 2.0.0, a site kept its switches in the property `disabledFeatures` of its node
`/sites/<site>/content-governance`, with the keys of the drawer tabs. When the module starts, it moves
them into the `off` list of the layout of the site, and removes the property. A site with no layout
gets a layout that places no domain. The keys that changed take the id of their domain or subdomain:

| Key before 2.0.0 | Id in the layout |
|---|---|
| `audit` | `quality` |
| `audit.jahia` | `health` |
| `audit.links`, `audit.accessibility`, `audit.vitals`, `audit.ecodesign`, `audit.seo`, `audit.readability` | `links`, `accessibility`, `vitals`, `ecodesign`, `seo`, `readability` |
| `geo.crawler` | `geo.crawlers` |

The other keys keep their id, such as `geo`, `geo.citations`, `compliance`, `governance` and `chat`.

### The defaults of every site

The system site has no layout: its tree is the defaults of every site. A server administrator changes
them in Administration > Server > Configuration > Content governance rules, which is the screen of a
site without its panels and its reset. The mutation `saveSiteLayout("systemsite", layout)` takes the
same JSON, and needs the permission `admin` on the root node. It writes into the tree:

- The order of each array becomes the order of the child nodes. A node that the layout does not name
  keeps its place, after the named ones.
- A subdomain moves under the domain that holds it, and a rule under its subdomain.
- Each named node takes its default switch, the property `enabled`: off when `off` names it, on
  otherwise.

The seeder keeps a moved or switched node as an administrator change. The fields `switchedOn` of
`contentDomains` and `contentRules` give the switch of an item itself, whatever its parent: in the layout
of a site, else its default, and on `systemsite` its default switch.

### Which rules apply to a site

A rule runs on a site when all of these are true:

- The layout of the site does not switch it off.
- The layout places it, or its `sites` include the site and it is enabled.
- Its subdomain on the site, and the domain of that subdomain, are on.
- The site installs the module that ships the rule. A rule that the site or `systemsite` adds needs no
  module.

Example: an administrator sets the `sites` of the domain `geo` to `digitall`. The site `luxe` then
has the SEO & GEO tabs off, and their rules, such as `seo.title` and `geo.fetched`, do not run there.
A site whose layout places the domain `geo` keeps it on.

The GraphQL field `contentDomains(siteKey, language, includeOff)` gives the domains of a site in the
order of its layout. Each domain comes with its subdomains, and with its label and its help in the
language. With `includeOff`, the field also gives the domains and the subdomains that are off. The
field `on` tells whether an item is on. The field `isNew` marks an item that the saved layout of the
site names nowhere, such as an item that a module shipped after the save. A layout that names fewer
items marks the others as new too.

The field `contentRules` gives the `subdomain`, the `order`, `enabled` and `isNew` of each rule on the
site. The drawer follows the layout of the site. Its main tabs are the domains that are on, in the
order of the site, and each domain shows its subdomains that are on as sections. A finding shows in the
section of the subdomain of its rule. Example: a site moves `seo.canonical` to `links`, and the Links
section lists the finding of `seo.canonical`.

## How a module adds a check

A module registers a check as an OSGi service of the interface `ContentCheck`, from the package
`org.jahia.community.contentgovernance.check.spi` that content-governance exports. The property
`check.id` holds the id that the evaluator of a rule names:

```java
@Component(service = ContentCheck.class, property = "check.id=acme.erpPrice")
public class ErpPriceCheck implements ContentCheck {
    public Set<Scope> scopes() { return Set.of(Scope.VALUE); }
    public List<Finding> check(CheckInput input, Rule rule) { ... }
}
```

Content Governance calls `result(input, rule)` of a check, which gives the result of the rule:
`CheckResult(ruleId, passed, values, findings)`. Its default method wraps `check`: the rule passes when
there is no finding, with no value. A check that measures values overrides it to put them in the
result, such as the length and the text of a title:

```java
public CheckResult result(CheckInput input, Rule rule) {
    return CheckResult.of(rule, Map.of("length", 92, "text", "Annual report…"), check(input, rule));
}
```

The module ships the rule of the check with the header `Jahia-Content-Rules`, as the section
[How a module ships rules](#how-a-module-ships-rules) shows, with `evaluator: acme.erpPrice` and
`checkType: CODE`. The test
module of this repository, `tests/jahia-module`, does both, with no change to content-governance. So does
the module `extensions/heading-levels`, which ships the rules of the headings.

A check states the scopes in which it runs:

| Scope | What the check reads | Who runs it today |
|---|---|---|
| `VALUE` | One value that an editor writes. | The GraphQL field `checkText` and `frame.check` of the editorial frame. The Compliance scan runs the rules of the subdomains of the domain `compliance` on each text, but `readability`, whose rules measure a whole page. |
| `PAGE` | The HTML of a rendered page or content item. | The page check (`HtmlCheck`): the GraphQL field `checkPage`, which the drawer reads, `frame.check` with a path, the tool `audit.accessibility`, `checkText` with the scope `PAGE`, and the SEO checks of GEO readiness on the HTML that a crawler gets. |
| `SITE` | A whole site: the input names the site and holds no text. | The site rules (`SiteRules`): the site scan of GEO readiness, once per scan, and the button **Run the site rules** of **Additional > Site quality**. The checks `geo.robotsPresent`, `geo.llmsPresent` and `geo.namedInRobots` run in this scope. A rule whose check runs in this scope only is a site rule, and the drawer of a page never shows its findings ([`../site-quality.md`](../site-quality.md)). |

A run applies each rule that the site keeps on and whose check is registered for the scope. It gives
one result per rule, passed or failed. Each finding carries the id of the rule, its severity, and
the text that breaks the rule. A check may give a finding its own severity, such as the severity that
a model judges. The drawer shows a rule with the most serious severity of its findings. A check that throws an exception
gives no result, and the other checks still run. One rule gives 50 findings or fewer on one input.

A finding on a value can also carry values, which the Compliance section and `frame.check` read:

| Value | What it holds |
|---|---|
| `start` | The place where the text of the finding starts, in the value as a reader reads it: tags removed, entities decoded, white space collapsed. |
| `end` | The place where the text of the finding ends, excluded. |
| `term` | The term of the rule that the text holds, such as "click here". |
| `replacement` | What to write instead, such as "select". |
| `fix` | What a check proposes to write instead, such as a sentence that a model rewrote. The occurrence of the finding shows it. |

Example: `{start: 4, end: 14, term: "click here", replacement: "select"}` in "Now click here to buy".
With no `start`, the Compliance section marks the first place of the text of the finding.

A finding on a page can carry two values that the tool `audit.accessibility` reports beside it, since
`check.spi` 1.3:

| Value | What it holds |
|---|---|
| `wcag` | The WCAG 2.2 success criterion that the finding breaks, such as `1.3.1`. |
| `scope` | What the rule reads: `item` for an element and its content, `page` for the whole page. |

The HTML of an input of the scope `PAGE` is a whole page, or one content item rendered with its own view.
`CheckInput.renderedItem()` is true for a content item, which the fact `content-governance:renderedItem`
holds. A rule of the whole page, such as one `h1`, gives no finding on a content item.

A check whose rules act on each other implements `RuleSetCheck` instead of `ContentCheck`. A run
then calls it once per input, with all its rules, and gives each finding to the rule that it names.
By default each of these rules gets a result with no value, which passes when the rule has no finding.
A check that overrides `results` gives each rule its own result with values, such as `{score: 72}`
for a rule with `view: score`. Example: a check that asks an ERP once for the prices of a page, for its
rule of the currency and its rule of the VAT.

```graphql
query {
  contentGovernance {
    checkText(path: "/sites/digitall/home", language: "en", text: "The kit costs 12.50 EUR.") {
      ruleId severity text context
    }
  }
}
```

`threshold` and `presence` judge a value that the caller measured. The caller gives it as the fact
of the input whose key is the id of the rule: `input.withFact("seo.title", 72)`. With no such fact,
they find nothing. The values of their result are the ones that the caller gives with
`input.withValues("seo.title", Map.of("length", 72, "text", "…"))`. Without them, `threshold` gives
`value`, the measured number.

A caller may also measure each place of the content, and give the list of `ThresholdCheck.Place` as the
fact `ThresholdCheck.placesOf(ruleId)`. A rule that fails then gives one finding for each place outside the
limits, in the order of the list. Each finding carries the value of its place as its text, and the context,
the locator and the values of the place.

The rule `readability.longSentences` gives one finding for each sentence longer than its maximum, the
longest first. The text of the finding is the number of words, so the title still names the longest
sentence. The context is the sentence, and the values of the finding name the sentence for a fixer:

| Value | What it holds |
|---|---|
| `sentence` | The whole sentence, as the text of the page reads it. |
| `words` | The number of words of the sentence, such as 31. |

Example: `{text: "31", context: "When the …", values: {sentence: "When the …", words: 31}}`. The finding
has no locator.

A measure rule has no limit: its check finds nothing and gives values only, so the rule always
passes. The drawer shows these values, and a site switches the rule off in its layout to hide them.
Example: `readability.statistics` gives the word count and the reading time of the Readability tab.

The checks of SEO, readability, links and Jahia health run on the server, as checks of the scope
`PAGE`, and the drawer shows their findings.

Some rules need a browser, because they measure what a
browser loads and runs: axe-core, the web vitals and eco-design. Such a rule states `runtime: browser`.
Its check is an entry of the registry of jContent, and the drawer runs it on the preview of the page.
[`drawer-entries.md`](../drawer-entries.md#add-a-check-that-runs-in-the-browser) states how a module
adds one, with no Java code. The server never runs a rule of the browser, so the tools for agents never
report it, and shows it as active. A browser rule never blocks, even when its node sets `blocking`.

## One id for each practice

Version 1.12 keeps one rule id for each practice. A check on the server and a check in the drawer
report one practice under the same id.

| Removed id | Kept id |
|---|---|
| `seo.imageAlt`, `geo.imageAlt` | `html.imageAltMissing` |
| `seo.lang` | `html.pageLanguageMissing` |
| `seo.langMatches` | `html.pageLanguageMismatch` |
| `seo.singleH1` | `html.headingH1Missing` when the page has no h1, `html.headingH1Multiple` when it has more than one |
| `readability.headingSkips` | `html.headingLevelSkipped` |
| `seo.genericAnchors` | `html.linkTextVague` |
| `html.pageTitleMissing` | `seo.title`: a missing title has the length 0 |
| `html.pageDescriptionMissing` | `seo.metaDescription`: a missing description has the length 0 |
| `health.graphqlUnavailable` (2.0) | None: the drawer reads the state of the content from the check of the server, and a check that fails shows as unfinished in its tabs |

The tree of the system site keeps the nodes of the removed ids until content-governance starts
again. Then the table of
[How a new version of a module updates the rules](#how-a-new-version-of-a-module-updates-the-rules)
applies. The module removes a node that nobody changed. A node that an administrator changed stays,
with `retired` set. No module registers its check any more, so its rule shows as inactive and names
its own id as the missing check. `geo.imageAlt` is the exception: its evaluator `threshold` stays
registered, but no caller measures its value, so it gives no finding. To keep a change, such as a
severity, set it again on the node of the kept id.

## How a check reads the rules

`ContentRules` gives the rules of a site in three layers, the most specific last:

1. The rules that the modules of the site ship.
2. The rule nodes of `systemsite`, which apply to every site: the tree, and any other rule node there.
3. The rule nodes of the site whose id no module ships and `systemsite` does not hold.

A node of `systemsite` replaces the shipped rule of its id, and keeps the shipped values that it lacks.
A node of `systemsite` of a rule that a module ships applies only to a site that enables that module. A
node of the site adds a rule of its own, and a node of the site with the id of another rule changes
nothing. The rules then apply as [Which rules apply to a site](#which-rules-apply-to-a-site) states.
Example: a node `brand.noClickHere` in `/sites/systemsite/contents` applies to every site, and a node
`seo.title` of `digitall` changes nothing.

- The Java checks of GEO readiness read the rules of the site through `ContentRules.forSite`. A site
  scan reads them once, at its start.
- The checks of Page quality on the server read them through `ContentRules.forPath`, at the start of
  each check. The drawer reads them through the GraphQL field
  `contentGovernance.contentRules(siteKey)`, at the start of each audit, for the checks of the
  browser, the limits in the texts of a finding, and the advice of a rule that no tab words. Each
  rule gives its `checkType`, `evaluator`, `runtime` and `blocking` there too.
- The SEO assist reads the ranges of `seo.title` and `seo.metaDescription`, and states them in its
  prompt.
- The editorial frame reads the rules of the check type `PATTERN` from the live workspace, and the
  prompt of a model carries them. `frame.check` runs the rules of the edit workspace through the
  check registry, as the Compliance scan does.
- A rule with no node, and a site that cannot be read, use the values that the module ships.

Each finding carries the id of its rule: `rule` on a recommendation of Page quality, and `rule` on a
check of GEO readiness. The site scan of GEO readiness stores the rule of each check in `rules`,
beside `severities`.

GEO readiness shows three severities. `critical` stays critical. `serious` and `moderate` show as
important. `minor` shows as advisory.

## What the catalog does not hold

- The catalog holds no value of a measure rule, such as the tag checklist of SEO. A check measures
  these values on each page.
- The limits of a scan, such as the number of links that the Links tab checks, are not rules.
- The length hints of the social card of the SEO assist (`og:description`) are not rules.
- The instructions that ai-assistant gives a model for an SEO review state the default ranges of
  `seo.title` and `seo.metaDescription`. A change on a site does not reach them.

## The rules of this module

| Rule | Evaluator | Severity | Limits | Fixed by |
|---|---|---|---|---|
| `seo.title` | `threshold` | serious | minimum 30, maximum 60 characters | editor |
| `seo.metaDescription` | `threshold` | serious | minimum 50, maximum 160 characters | editor |
| `seo.indexable` | `seo.indexable` | critical | none | editor |
| `seo.followLinks` | `seo.followLinks` | moderate | none | editor |
| `seo.canonical` | `seo.canonical` | moderate | none | developer |
| `seo.openGraph` | `seo.openGraph` | moderate | none | editor |
| `seo.structuredData` | `seo.structuredData` | moderate | none | developer |
| `seo.structuredDataValid` | `seo.structuredDataValid` | serious | none | developer |
| `seo.duplicateTags` | `seo.duplicateTags` | moderate | none | developer |
| `seo.metadataMismatch` | `seo.metadataMismatch` | moderate | none | developer |
| `seo.tags` | `seo.tags` | minor | none: a measure | none |
| `geo.fetched` | `geo.fetched` | critical | none | administrator |
| `geo.reachable` | `geo.reachable` | critical | none | administrator |
| `geo.policyMatchesReality` | `geo.policyMatchesReality` | serious | none | administrator |
| `geo.noClientRedirect` | `geo.noClientRedirect` | critical | none | developer |
| `geo.namedInRobots` | `geo.namedInRobots` | minor | none | administrator |
| `geo.guestReadable` | `geo.guestReadable` | critical | none | administrator |
| `geo.contentInInitialHtml` | `threshold` | critical | minimum 50 words | developer |
| `geo.sameContentForCrawlers` | `threshold` | critical | minimum 0.5 ratio | administrator |
| `geo.headingOutline` | `geo.headingOutline` | minor | none | editor |
| `geo.dateModified` | `geo.dateModified` | minor | none | developer |
| `geo.robotsPresent` | `geo.robotsPresent` | serious | none | administrator |
| `geo.llmsPresent` | `geo.llmsPresent` | minor | none | administrator |
| `readability.flesch` | `threshold` | moderate | minimum 50 points (a higher score reads easier) | editor |
| `readability.lix` | `threshold` | moderate | maximum 44 points (Danish, Norwegian and Swedish) | editor |
| `readability.longSentences` | `threshold` | minor | maximum 25 words | editor |
| `readability.longParagraphs` | `threshold` | moderate | maximum 80 words | editor |
| `readability.thinContent` | `threshold` | minor | minimum 300 words | editor |
| `readability.statistics` | `readability.statistics` | minor | none: a measure | none |
| `readability.headings` | `readability.headings` | minor | none: a measure | none |
| `ecodesign.pageWeight` | `ecodesign.pageWeight` | moderate | maximum 1024 kilobytes | developer |
| `ecodesign.requests` | `ecodesign.requests` | moderate | maximum 70 requests | developer |
| `ecodesign.domSize` | `ecodesign.domSize` | moderate | maximum 1500 elements | developer |
| `ecodesign.lazyLoading` | `ecodesign.lazyLoading` | moderate | none | developer |
| `ecodesign.imageFormats` | `ecodesign.imageFormats` | moderate | none | editor |
| `ecodesign.oversizedImages` | `ecodesign.oversizedImages` | moderate | none | editor |
| `html.*` | the id of the rule | see below | none | see below |
| `ecodesign.imageDimensions` | `ecodesign.imageDimensions` | moderate | none | developer |
| `ecodesign.webFonts` | `ecodesign.webFonts` | minor | maximum 2 files | developer |
| `ecodesign.autoplay` | `ecodesign.autoplay` | moderate | none | editor |
| `ecodesign.thirdParty` | `ecodesign.thirdParty` | moderate | maximum 5 hosts | developer |
| `ecodesign.heavyAssets` | `ecodesign.heavyAssets` | moderate | maximum 300 kilobytes | developer |
| `ecodesign.webVitals` | `webVitals` | minor | none: a measure, which always passes | developer |
| `links.broken` | `links.broken` | critical | none | editor |
| `links.hardcodedUrls` | `links.hardcodedUrls` | moderate | none | editor |
| `links.mixedContent` | `links.mixedContent` | serious | none | developer |
| `links.blankNoopener` | `links.blankNoopener` | minor | none | developer |
| `health.rawI18nKeys` | `health.rawI18nKeys` | critical | none | developer |
| `health.unpublishedChanges` | `health.unpublishedChanges` | serious | none | editor |
| `health.missingTranslations` | `health.missingTranslations` | serious | none | editor |
| `health.placeholderText` | `health.placeholderText` | serious | none | editor |

The rules `html.*` are the rules of the HTML check, and
[`html-rules.md`](../page-quality/html-rules.md) lists them. Each rule names a check of its own id,
and takes the subdomain `accessibility`.

Every rule whose id starts with `axe.` or `ecodesign.` runs in the browser. Each eco-design rule
names the check of one measure. A site that adds a rule of the same evaluator with another limit
gets a second result.
`ecodesign.webVitals` is a measure: it always passes, and its values are the figures of the Web Vitals
tab. A site switches it off in its layout to hide them.

Each check of axe-core that the drawer runs is a rule `axe.<id of the axe-core rule>`, such as
`axe.color-contrast`. Its evaluator is `axe`, and its severity is the impact of axe-core. A site
switches a check off in its layout, and axe-core then does not run it there. The check gives no
violation and no item to review, and the level scores leave it out. The drawer shows the severity of
the rule beside the impact of axe-core. It shows the help text of axe-core in the language of the
editor. An administrator replaces this text with a title on the rule in the system site.

Six rules that axe-core marks experimental ship switched off: `axe.css-orientation-lock`,
`axe.focus-order-semantics`, `axe.hidden-content`, `axe.p-as-heading`, `axe.table-fake-caption` and
`axe.td-has-header`. A site switches one on in its layout, and an administrator switches one on for
every site on its node in the system site.
