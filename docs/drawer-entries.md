# Add an entry to the drawer from another module

Another module can add five kinds of entry to the drawer of content governance:

- a panel, which is a whole screen of the drawer with its own button in the header of jContent,
- a tab in the section bar of the governance panel,
- an action on a finding,
- a fixer, which proposes a fix of a finding,
- a check that runs in the browser, on the preview of the page.

A module adds an entry to the registry of jContent (`@jahia/ui-extender`) when jContent starts.

The drawer holds the panels, and one drawer is open at a time. The governance panel holds the tabs.
Content governance registers the governance panel through the same registry. The key of the
governance panel is `governance`.

The first tabs of the governance panel are the domains of the layout of the site, such as Page
quality. They come in the order of the site. Each domain shows its subdomains as sections, such as Accessibility.
Content governance does not register these tabs: the drawer reads the layout of the site from the
GraphQL field `contentDomains`. [The catalog of the rules](content-rules/catalog.md#domains-and-subdomains)
states the layout. The tabs of other modules come after the domains.

A tab that another module adds gets these features:

- a switch on the screen Rules & domains, which a site administrator turns off,
- its serious findings in "Fix first",
- a history of its findings per page and language.

Example: the AI assistant adds its chat as the panel `chat`, and the action "Fix with the assistant"
to each finding. The action opens the chat with the finding. On a Jahia with no AI assistant, the
drawer has no chat and the findings have no such action.

## Choose an entry

Ship rules first, and add a tab only when no rule can show the result. A rule shows in the section of
its subdomain, with the same card as every other rule. The site places it and switches it off on the
screen Rules & domains. Use the entries in this order.

| Order | Entry | When |
|---|---|---|
| 1 | A rule with a check, on the server or in the browser | Always first. The [catalog of the rules](content-rules/catalog.md#how-a-module-ships-rules) states its file. |
| 2 | The key `view` of the rule | The result is a set of values: `fact` shows them as label and value lines, and `score` as score tiles. |
| 3 | The key `trigger: manual` of the rule | The rule is slow or costs money, such as a rule that calls a model. The section of its subdomain then offers Run. |
| 4 | A fixer | The module can propose what to write instead of a finding. |
| 5 | A tab, as a last resort | The screen is no result of a rule, such as a chat or a review with its own steps. |

[The result patterns](result-patterns.md) define the card, the facts, the scores and the banner that
the drawer shows. A tab of another module gets them from the registry, as the section
[Add a tab](#add-a-tab) shows.

## Add a panel

A panel is an entry of the type `contentGovernancePanel`.

```js
import {registry} from '@jahia/ui-extender';
import {Comments} from '@jahia/moonstone';
import {ChatPanel} from './ChatPanel';

registry.add('contentGovernancePanel', 'chat', {
    label: 'ai-assistant:chat.label',
    buttonLabel: 'ai-assistant:chat.open',
    buttonIcon: <Comments/>,
    order: 10,
    settingsHelp: 'ai-assistant:chat.settingsHelp',
    component: ChatPanel
});
```

| Field | Value |
|---|---|
| key | The id of the panel, as the second argument. Give a key that names your module. |
| `label` | The name of the panel, as a translation key with its namespace. The drawer shows it as its title. The site settings show it too. |
| `buttonLabel` | The label of the button of the panel in the header of jContent, as a translation key. |
| `buttonIcon` | The icon of the button, as a React element. |
| `order` | A number. A lower order puts the panel further to the left. The governance panel has the order 0, so use 10 or more. |
| `settingsHelp` | What the site settings say about the panel, as a translation key. Optional. |
| `showOnNodeTypes` | The node types where the button shows. Optional. The default is `['jnt:page', 'jmix:mainResource']`. |
| `useAvailable` | A React hook that returns `true` when the button can show. Optional. See [When the button shows](#when-the-button-shows). |
| `component` | The React component that renders the panel. |

A key starts with a letter, then holds letters, digits, `_` or `-`, at most 64 characters in all.
The `off` list of the layout of a site stores the keys of the panels and of the tabs in one list. For
this reason, the drawer leaves out a tab whose key is the key of a panel. The drawer also leaves out a panel with
another key, and a panel with no label, no button label or no component.

The component receives these props:

| Prop | Value |
|---|---|
| `path` | The path of the page or the main resource in the drawer, such as `/sites/digitall/home`. |
| `language` | The language of the content in the Jahia form, such as `en` or `zh_CN`. |
| `context` | The object that the last call of `openPanel` gave the panel, or `null`. See [Open a panel](#open-a-panel). |
| `onClose()` | Closes the drawer. |
| `settings` | The site settings, such as `settings.disabled`, the ids that are off on the site. |
| `isOn(tab, part)` | `true` when the site keeps the governance panel, a tab and its part on. |

The panel mounts the first time the drawer shows it, and it stays mounted while the drawer is open.
When the editor switches to another panel and back, the panel keeps its state. The component can be
a `React.lazy` component, and the drawer shows a loader while the code loads. If the component
throws an error, the panel shows a message and the console shows the error.

### When the button shows

The button of a panel shows when all these conditions are true:

- The site enables content governance.
- The site keeps the panel switched on.
- The node in view has one of the node types of `showOnNodeTypes`.
- The hook `useAvailable` returns `true`, when the entry has one.

The hook `useAvailable` receives `{path, language, siteKey, settings, isOn}` as its argument. The
hook returns `true` to show the button. Any other value hides the button, so the hook can return
`undefined` while it loads. Example: the chat shows its button only to a user who may use the
assistant on the site.

The drawer calls the hook in the same component on every render, so the rules of React hooks apply.
The governance panel uses the hook too. Its button shows while the layout of the site keeps a domain
on, or while the site keeps a tab of another module on.

### The button of a panel

The buttons in the header of jContent are the switch between the panels. The drawer has no switch of
its own.

A press on the button of a panel opens the drawer on that panel. If the drawer is open on another
panel, the drawer shows the panel of the button. A second press on the button of the panel in view
closes the drawer.

The button of the panel in view is pressed: it has `aria-pressed="true"` and the accent color.

### The site switch of a panel

The screen jContent > Additional > Content governance > Rules & domains lists every panel of the registry, with a switch
for each one. The domains of the governance panel follow the switch of the governance panel. A panel
that the site switched off has no button and is not in the drawer. The layout of the site stores its
key in its `off` list.

When the site switches the governance panel off, every domain and tab of the governance panel is off
too. The server then refuses their calls, and their site dashboards say that they are off. They keep
their own switches.

A server may need to refuse the calls of a panel that is off. The module of the panel then reads the
switch of its panel from the site settings, whose `disabled` lists every id that is off on the site:

```graphql
query {
  contentGovernance {
    siteSettings(siteKey: "digitall") { moduleEnabled disabled }
  }
}
```

The panel is off when `disabled` holds its key.

## Open a panel

Content governance gives other modules a function that opens the drawer on a panel. The function is
in the registry:

```js
const drawer = registry.get('contentGovernanceApi', 'drawer');
drawer?.openPanel('chat', {finding, path, language});
```

`openPanel(id, context)` opens the drawer of the page in view on the panel `id`. If the drawer is
open on another panel, the drawer shows the panel `id`. The component of the panel receives `context`
in its prop `context`.

- Each call gives the panel a new object, so a second call with the same values changes the prop
  too. A panel can react to each call with an effect on `context`.
- A call with no context shows the panel and keeps its last context.
- The context of a panel stays while the editor switches to another panel. It is `null` again the
  next time the drawer opens.

`openPanel` returns `true` when a drawer opened the panel. It returns `false` in these cases:

- No drawer button is in view, for example in Content Editor.
- No module registered the panel `id`.
- The site switched the panel off.
- The panel cannot show on the node in view.

Example: the action "Fix with the assistant" is an action on a finding. Its `onClick` calls
`openPanel('chat', {finding, path, language})`, and the chat opens with that finding.

The governance panel reads `{section}` from its context and shows that tab. The value is the key of a
tab of another module, the id of a domain, or the id of a subdomain. For a subdomain, the panel shows
its domain and opens its section. Example: `{section: 'terms'}` shows Compliance with the section
Terms open.

## What a tab and an action receive

Each tab and each action on a finding receives three values from the drawer.

| Prop | Value |
|---|---|
| `path` | The path of the page or the main resource in the drawer, such as `/sites/digitall/home`. |
| `language` | The language of the content in the Jahia form, such as `en` or `zh_CN`. |
| `findings` | The list of the findings that the tabs of the governance panel found so far. |

### A finding

A finding is an object with these fields:

| Field | Value |
|---|---|
| `rule` | The id of the rule that the finding reports, such as `audit.seo.shortTitle`. |
| `key` | The key of the finding. It is unique in the list. |
| `section` | The tab that shows the finding: the id of a domain, such as `quality`, or the key of a tab of another module. |
| `tab` | The subdomain that shows the finding, such as `accessibility`, or the part of the tab of another module. It is `null` for a tab with no parts. |
| `severity` | `critical`, `serious`, `moderate` or `minor`, as axe-core names its impacts. |
| `title` | What is wrong, translated into the language of the editor's interface. |
| `detail` | What to do, translated. Only a finding of Page quality has this field. |
| `count` | The number of elements that fail the rule. Only an accessibility violation has this field. |

Today the id of a rule has one of these forms:

- `audit.a11y.<axe-core rule>`: an accessibility violation, such as `audit.a11y.image-alt`.
- `audit.<results>.<rule>`: a recommendation of the page check, such as `audit.seo.seo.title`. The
  part `<results>` names where the audit keeps the recommendation, such as `seo` or `a11y`. The
  recommendations of the rules of the other subdomains go to `other`.
- `<subdomain>`: a subdomain that the GEO check found something in, such as `geo.crawlers`.
- `<rule>`: the rule of a term that the page uses, such as `brand.seamless`.
- The key that a tab of another module gives its finding.

These ids can change. The issue
[content-governance#70](https://github.com/Jahia/content-governance/issues/70) gives each rule one
id, and the field `rule` will then carry that id.

### When the list of findings changes

A check of content governance runs the first time the drawer shows a domain that reads it, and the
drawer opens on its first domain. The list therefore grows while the editor opens the other domains.
Each time the list changes, the drawer renders each entry again with the new list.

The list holds the findings of the tabs that the page can use. A tab that is greyed out in the
section bar adds no finding.

## Add a tab

A tab is the last resort: [Choose an entry](#choose-an-entry) lists what comes first. A tab shows its
results with the result patterns of the drawer, which
`registry.get('contentGovernanceApi', 'results')` gives: `ResultCard`, `PassedFold`, `FactBlock`,
`ScoreBlock` and `ResultBanner`. [The result patterns](result-patterns.md) define their props.

A tab is an entry of the type `contentGovernanceDrawerTab`, with the target `contentGovernanceDrawer`.
The tab shows in the section bar of the governance panel. The section bar is the main tab bar of the
drawer, under its header. The domains of the layout of the site come first, such as Page quality,
and the tabs of other modules come after them.

```js
import {registry} from '@jahia/ui-extender';
import {ReviewTab} from './ReviewTab';

registry.add('contentGovernanceDrawerTab', 'myModuleReview', {
    targets: ['contentGovernanceDrawer:10'],
    label: 'my-module:drawer.review.label',
    help: 'my-module:drawer.review.help',
    tabs: [{id: 'summary', label: 'my-module:drawer.review.summary', help: 'my-module:drawer.review.summaryHelp'}],
    component: ReviewTab
});
```

| Field | Value |
|---|---|
| key | The id of the tab, as the second argument. Give a key that names your module. |
| `targets` | `contentGovernanceDrawer:<priority>`. A lower priority puts the tab further to the left, after the domains. |
| `label` | The name of the tab, as a translation key with its namespace. |
| `help` | The tooltip of the tab, as a translation key. Without it, the tooltip shows the label. |
| `settingsHelp` | What the site settings say about the tab, as a translation key. Without it, the settings show the help. |
| `tabs` | The parts of the tab that the site settings switch on or off, in order. Each part is `{id, label, help}`, with translation keys. A part with no id or no label is left out. |
| `requirePage` | `true` greys the tab out on a main resource that is not a page. |
| `requireWrite` | `true` greys the tab out for an editor who cannot write the page. |
| `component` | The React component that renders the content of the tab. |

A key and the id of a part start with a letter, then hold letters, digits, `_` or `-`, at most 64
characters in all. The layout of a site stores these ids. The drawer leaves out a tab with another key,
and a tab whose key is the key of a panel. It also leaves out a tab with no label or no component.

The component receives `path`, `language` and `findings`, and these props:

| Prop | Value |
|---|---|
| `onCount(count)` | Shows a count badge on the tab. A count of 0 removes the badge. |
| `onFindings(findings)` | Gives the findings of the tab to "Fix first" and to the other entries. Call it again each time they change. |
| `isOn(part)` | `true` when the site keeps that part of the tab on. |
| `saveFindings(findings)` | Stores the findings as the latest run of the tab on the page. It returns a promise of the stored run, or of `null` when the server refused it. |
| `fetchHistory()` | Returns a promise of the stored runs of the tab on the page, newest first. |
| `settings` | The site settings, such as `settings.disabled`, the ids of the panels, domains, subdomains, tabs and parts that are off on the site. |
| `requestedTab` | `{tab, at}` when "Fix first" opens a finding of the tab, so the tab shows the part `tab`. Otherwise `null`. |
| `onClose()` | Closes the drawer. |
| `onReopen()` | Opens the drawer again on the governance panel and this tab. |

The tab mounts the first time the editor opens it, and it stays mounted while the drawer is open. The
component can be a `React.lazy` component, and the drawer shows a loader while the code loads. If the
component throws an error, the tab shows a message and the console shows the error. The other tabs
of the drawer continue to work.

### The site switch

The screen Rules & domains lists, in its card **Tabs of other modules**, every tab of the registry that
no domain of the tree holds. Each tab has a switch, and each of its parts has a switch too. The layout
of the site stores the ids that a site administrator switched off, so a new tab is on until then. A
tab that the site switched off is not in the drawer. The server refuses to store or read its history.

The same screen switches the domains and the subdomains of content governance. The button of the
governance panel shows when the site keeps the governance panel on, and keeps a domain or a tab on.

### "Fix first"

"Fix first" shows only where the server shows it (`SHOW_FIX_FIRST` in
`org.jahia.community.contentgovernance.drawer.cfg`, hidden by default). A tab gives its findings
through `onFindings` all the same: they also colour its count and reach the other entries.

"Fix first" lists the 5 most serious findings that are critical or serious, from the tabs that the
page can use. Findings of the same severity keep the order of the tabs. The drawer sets the field
`section` of each finding of a tab to the key of the tab. "Open" in "Fix first" then opens that tab.
The tab then receives the `tab` of the finding in `requestedTab`. "Open" on a finding of a domain
opens the domain and the section of the subdomain of the finding.

### The history

`saveFindings(findings)` stores the findings as one run of the tab, for every editor of the site. A
run holds these fields of a finding: `key`, `rule`, `tab`, `severity`, `title`, `detail` and `count`.
The server keeps the last 10 runs of each tab, per page and language. It keeps at most 500 findings
in a run, and cuts each text to 2000 characters.

The GraphQL API reads the runs of a tab:

```graphql
query {
  contentGovernance {
    pageAudits(path: "/sites/digitall/home", language: "en", tab: "myModuleReview") {
      tab auditedAt auditedBy
      summary { counts { tab count } total }
      results
    }
  }
}
```

`summary.counts` holds one count, under the key of the tab. The newest run also has `results`, which is
`{"findings": [...]}`. Without `tab`, `pageAudits` reads the runs of Page quality.

## The actions of a finding

The field "Fixed by" of a rule (`fixer` in the GraphQL field `contentRules`) names who fixes its
findings, and so picks the actions of each finding. The data of the finding then decides each action.

| Fixed by | Actions |
|---|---|
| Editor | Highlight, Edit, the actions of other modules, such as Fix with the assistant, and the fixers. |
| Developer | Highlight, and Copy for a developer, which copies the rule, the page, and the locator, the text and the context of each occurrence. |
| Administrator | Open the screen that fixes the finding, such as Additional › SEO › Robots.txt for `geo.robotsPresent`. |

A rule with no "Fixed by" counts as fixed by an editor.

- Highlight shows on an occurrence with a locator, or with words of the page: the `wording` value of
  an AI review, or the `sentence` value of a long sentence. It says "Item not found" when the page
  has neither.
- Edit shows on an occurrence that names a content item and a property, when the user may write the
  item. A check names them with `Finding.on(contentId, property)`, and the GraphQL finding gives
  `contentId` and `property`. Example: a finding of `seo.title` names the page and `jcr:title`.
- Open shows when a module registers the screen, the site uses that module, and the user has its
  permission.
- The ⋮ of a card shows only while one of its actions shows.

## Add an action on a finding

An action on a finding is a jContent action with the target `contentGovernanceFindingActions`. The
action receives `path`, `language`, `findings`, `finding`, which is the finding that the action
is on, and `panels`, the keys of the panels that the drawer can open on the page. The drawer shows
the actions of other modules on a finding that an editor fixes only.

```js
registry.add('action', 'myModuleFix', {
    targets: ['contentGovernanceFindingActions:10'],
    buttonLabel: 'my-module:drawer.fix',
    onClick: ({path, language, finding}) => openFix({path, language, rule: finding.rule})
});
```

The drawer shows an action with no component as a small button:

- `buttonLabel` is the translation key of the label, and `buttonLabelParams` gives its parameters.
- `buttonIcon` is the icon of the button.
- `isVisible: false` hides the button, and `enabled: false` disables it.
- `onClick` receives all the props of the action as its first argument, and the click event as its
  second argument.

To show an action on some findings only, give it a component. The component receives the same props
and a `render` prop, as an action of jContent does. In this example, the action shows on the
findings of the SEO tab only:

```jsx
const SeoFix = ({render: Render, ...props}) => (
    props.finding.rule.startsWith('audit.seo.') ? <Render {...props}/> : null
);
```

An action can open a panel with the finding, as the example in [Open a panel](#open-a-panel) does.
Such an action shows only when `panels` holds the panel, because a site may switch the panel off.

The actions of a finding show in three places:

- after each finding of "Fix first",
- after each recommendation of the page check, in the section of its subdomain,
- in each accessibility violation of the Accessibility section, and in each term of the compliance scan.

Other findings show their actions in "Fix first" only. They are the findings of the GEO check and the
findings of the tabs of other modules. "Fix first" lists the 5 most serious findings that are
critical or serious.

If an action throws an error, that action disappears from the finding and the console shows the
error. The other actions of the finding stay.

## Add a fixer of a finding

A fixer proposes what to write instead of a finding, and the editor copies the proposal or applies
it. A fixer is an entry of the type `contentGovernanceFixer`. The first fixer that applies to a
finding is a button on each occurrence of the finding. A finding with no occurrence shows the button
on its title line, beside its ⋯. The other fixers that apply sit in the ⋯. The drawer offers fixers on
a finding that an editor fixes only.

Example: a module rewrites a sentence that breaks the tone of the site.

```js
import {registry} from '@jahia/ui-extender';

registry.add('contentGovernanceFixer', 'acmeRewrite', {
    label: 'acme:fixers.rewrite',
    appliesTo: ({rule, finding}) => rule.checkType === 'AI' && finding.items.length > 0,
    run: async ({finding, occurrence, path, language, signal, document}) => {
        const text = occurrence ? occurrence.text : finding.items[0].text;
        const rewritten = await rewrite(text, language, signal);
        return {proposals: [{text: rewritten, original: text, reason: 'A friendly tone'}]};
    },
    apply: async ({proposal, finding, occurrence, path, language}) => save(path, language, occurrence, proposal.text)
});
```

In this example, `rewrite` and `save` are functions of the module.

| Field | Value |
|---|---|
| key | The id of the fixer, as the second argument. Give a key that names your module. |
| `label` | The label of the button. The drawer translates it with i18next, so it is a key with the namespace of the module, such as `acme:fixers.rewrite`. |
| `appliesTo` | A function that receives `{rule, finding}` and returns `true` when the fixer applies. It is the only way that a fixer matches a finding. |
| `run` | A function that returns a promise of `{proposals: [{text}], note}`. `note` is optional. |
| `apply` | An optional function that writes one proposal into the content and returns a promise. The module writes, and content governance writes nothing. Without `apply`, the editor copies the proposal. |
| `isAvailable` | An optional function that receives `{path, language, panels}` and returns `true`, or a promise of `true`, when the user may run the fixer on the page. The drawer asks once per page. Without it, the fixer is available. |

The drawer leaves out a fixer with no label, no `appliesTo` function or no `run` function, and the
console shows why. A fixer whose `appliesTo` throws an error does not apply. A fixer whose
`isAvailable` answers anything but `true`, or throws an error, does not show.

### What a fixer receives

| Argument | Value |
|---|---|
| `rule` | The rule of the finding, with the fields of the GraphQL field `contentRules`, such as `id`, `checkType`, `evaluator`, `severity`, `trigger` and `view`. |
| `finding` | `{rule, severity, title, detail, items}`. `items` holds the occurrences. |
| `occurrence` | The occurrence that the fixer runs on: `{text, context, locator, values}`, with the `locator` of the check as is, and `contentId` and `property` when the check names them. An element of an axe-core rule is `{text, context, locator}`: its HTML, why it fails, and its selector. It is null for a finding with no occurrence. |
| `path`, `language` | The page and the language of its content. |
| `signal` | An `AbortSignal`. The drawer aborts it when the editor clicks Cancel or Cancel all, runs the fixer again on the same occurrence, or closes the card. |
| `document` | The document of the preview of the page, or null when the preview is not loaded. A fixer reads the page there, and does not render it again. |

`apply` receives `{proposal, finding, occurrence, path, language}`. `proposal.text` is the text as
the editor left it, after an edit.

### What the editor sees

Each occurrence runs on its own, so the editor may run the fixer on two occurrences at once. The run
of an occurrence shows under its row, and the run of a finding with no occurrence under its advice.

| State | What the editor sees |
|---|---|
| Running | A loader, "Generating…" and Cancel. Cancel brings back the button. |
| Proposal | "Proposal · " and the label of the fixer, then `original` after "Before:". With two proposals or more, the editor chooses one. The chosen proposal is in a text field that the editor may change. Then `reason` and `note` as captions, and Apply when the fixer has `apply`, Copy, Regenerate and Discard. |
| Error | One line with the message of the error, and Retry. A run with no proposal shows "No proposal for this finding." A failed Apply keeps the proposal, with the message above its buttons. |
| Applied | "Applied:" with the text, and "The finding clears at the next audit." The finding stays until the check runs again. |

The drawer ignores the fields of a proposal other than `text`, `original` and `reason`.

### Generate all

A finding with two occurrences or more shows Generate all on its line "Findings (N)". Generate all
runs the first fixer on every occurrence that is not applied, three at a time. A fixer of the ⋯ runs
the same way. A bar above the occurrences shows the progress with Cancel all. Each occurrence then
shows its proposal in one text field, with Regenerate and Discard. The bar counts the proposals and
the errors, and offers Apply N and Discard all. Apply N asks on the same line before it applies, then
the bar counts what it applied.

## Add a check that runs in the browser

A check that needs a browser runs on the preview of the page, in the page check of the drawer. The
page check runs once for the drawer. It starts the first time the drawer shows a domain with a
subdomain of the page check, such as Page quality. Examples are axe-core, the web vitals and
eco-design. A check is an entry of the type `contentGovernanceCheck`, and it applies the rules whose evaluator is its own. Content Governance registers axe-core, the web vitals
and eco-design this way, as another module does.

Example: a module measures the contrast of the brand colors. It ships the rule `acme.brandContrast`,
with the evaluator `acme.contrast`, and it registers this check:

```js
import {registry} from '@jahia/ui-extender';

registry.add('contentGovernanceCheck', 'acmeContrast', {
    evaluator: 'acme.contrast',
    run: async ({document, window, rules, language, signal}) => rules.map(rule => {
        const failing = [...document.querySelectorAll('h1, h2')].filter(element => lowContrast(window, element));
        return {
            ruleId: rule.id,
            passed: failing.length === 0,
            values: {color: '#ffcc00'},
            findings: failing.map(element => ({text: element.outerHTML, locator: cssPath(element)}))
        };
    })
});
```

In this example, `lowContrast` and `cssPath` are functions of the module.

| Field | Value |
|---|---|
| key | The id of the check, as the second argument. Give a key that names your module. |
| `evaluator` | The evaluator of the rules that the check applies. |
| `run` | A function that checks the preview and returns a list of results, or a promise of that list. |

The drawer leaves out a check with no evaluator or no `run` function, and the console shows why.

### The rule of a check

A rule of a check of the browser states `runtime: browser` in its file, or on its node in jContent.
The server never runs such a rule, and it never stops a publication on it. The screen Rules & domains
lists the rule as any other. The file of the rule of the example is `acme.brandContrast.md`:

```markdown
---
id: acme.brandContrast
evaluator: acme.contrast
runtime: browser
subdomain: accessibility
severity: serious
label:
  en: "Contrast of the brand colors"
title:
  en:
    one: "{{count}} heading uses {{color}} on white"
    other: "{{count}} headings use {{color}} on white"
---
Use the dark variant of the brand color on a white background.
```

[The catalog of the rules](content-rules/catalog.md) states every key of a rule file. A module with no
Java code ships its rules and its check this way. The key `view` shows the values of the result as
facts or as scores. The key `trigger: manual` runs the rule only when an editor clicks Run in the
section of its subdomain.

### What `run` receives

| Argument | Value |
|---|---|
| `document` | The document of the preview, with the editing tooling removed. |
| `window` | The window of the preview, for its performance entries and its styles. |
| `rules` | The rules of the evaluator that the site keeps on. Each rule has the fields of the GraphQL field `contentRules`, such as `id`, `severity`, `minimum` and `maximum`. |
| `language` | The language of the interface of the editor, such as `fr`. |
| `signal` | An `AbortSignal`. The drawer aborts it when the time limit of the check is over. |

The drawer runs the checks one after the other, in the order that the modules added them. A check
runs only when the site keeps at least one rule of its evaluator on. The layout of the site switches a
rule off with its subdomain or its domain. A rule with no subdomain never runs.

Before the first check, the drawer sets the performance mark `contentGovernanceChecks` in the preview.
A check that measures what the page loaded leaves out the resources after that mark, because other
checks added them. The script of axe-core is one of them.

### What `run` returns

`run` returns one result per rule, in the shape of the results of the checks of the server:

```js
{ruleId, passed, values, findings: [{text, context, locator, values}]}
```

| Field | Value |
|---|---|
| `ruleId` | The id of the rule. The drawer drops a result for a rule that the check did not receive. |
| `passed` | `true` when the page keeps the rule. Without it, a result passes when it has no finding. |
| `values` | What the check measured, such as `{color: '#ffcc00'}`. The title and the advice of the rule can name each value that is a text, a number or a flag, as `{{color}}`. |
| `findings` | One finding per place that breaks the rule. The drawer keeps the first 50. |
| `text` | What the finding shows, such as the HTML of an element. |
| `severity` | An optional severity of the finding, such as the one that a model judges. It replaces the severity of the rule, and the card of the rule shows the most serious severity of its findings. |
| `context` | An optional text beside it, such as what fails. |
| `locator` | An optional CSS selector of the element in the preview. With it, the finding offers "Highlight on the page". |

The drawer merges these results with those of the server. A failed result shows in the section of the
subdomain of its rule, worded by its rule, like a finding of the server. Its count is the number of its
findings, unless `values` gives `count`.

### Time limit and failure

Each check has 60 seconds. A check that throws an error or runs out of time is left out. Its
sections open and show why, with **Re-run**, and the other checks still run. The drawer never stores such a partial
audit.

### Not checked

A rule of the browser that no check gave a result for shows under **Not checked** in the section of its
subdomain. No started module registers a check of its evaluator, or the check left the rule out. Such a
rule is neither passed nor failed.

## Limits

- The header of jContent reads the panels when it first draws their buttons. The drawer reads the
  layout of the site, the tabs and the actions on a finding when it opens. An entry that a module adds after that time
  shows the next time jContent draws its header, or the next time the drawer opens.
- The drawer opens on a page or a main resource, unless a panel names other node types. The
  governance panel always needs a page or a main resource.
