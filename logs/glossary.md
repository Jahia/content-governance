# Glossary

The words of content governance 2, one name per thing. The code, the GraphQL API, the logs and the interface
use these words. A section on v1 uses these words too, and keeps the names of v1 code as they are.

## The story

A contributor writes a rule in a domain and sets the severity of each of its checks. On a page or another main resource, they open the content governance panel and start an
audit. The audit runs on the server and outside it, each rule through its inspector, and the contributor
sees the issues of the main resource, major or minor, grouped by content or by domain, and fixes them. The site
view gathers the stored issues of every main resource of the site with the issues of the site rules.

## Words

| Word | Meaning | In code |
|---|---|---|
| **Contributor** | The person who writes rules, starts audits and fixes issues. What each contributor may do is a matter of permissions. | not in code |
| **Rule** | A JCR node with one or many checks, which create issues. Every rule extends one abstract node type ([003](003-the-rule-type-selects-its-inspector.md)). | `Rule`, `contentgovernance:rule` |
| **Rule type** | The node type of a rule. It selects the inspector and holds the fields of its kind of rule. | `Inspector.ruleNodeType`, `Rule.inspector` |
| **Check** | One kind of problem that a rule finds, such as one axe-core rule, or a meta description that is too short. Its inspector declares its checks, and a rule sets each one to major, minor or disabled ([018](018-a-rule-has-checks.md)). | `Inspector.checkIds`, `Rule.checks`, `Issue.checkId` |
| **Domain** | A folder of rules under `contents/content-governance` of a site or of the system site. The tree of the domains is the only statement of where a rule belongs ([005](005-the-tree-is-the-layout.md)). A domain of the first level is a tab of the panel and of the site view, and a deeper one a section of its tab ([043](043-domains-are-tabs-and-sections.md)). | `jnt:contentFolder`, `Rule.domain` |
| **Scope** | The audit that runs a rule and stores its issues: a main resource audit or a site audit. The inspector of a rule type decides its scope; where the rule runs is the kind of the inspector, server or foreign ([017](017-the-inspector-decides-the-scope.md)). | `Inspector.scope`, `Scope`: `MAIN_RESOURCE`, `SITE` |
| **Severity** | How much an issue matters: major, the contributor must fix it, or minor, it is nice to fix. The rule sets it for each check, and an issue takes it when read. No issue blocks publication ([010](010-severity-never-blocks.md)). | `Severity`: `MAJOR`, `MINOR` |
| **Inspector** | The OSGi component of one rule type, which declares its scope and its checks. It is a server inspector or a foreign inspector. It also owns the texts of its issues and, in part 3, their fixes. | `Inspector` |
| **Server inspector** | An inspector that inspects a batch of its rules at once on the server and creates their issues. | `ServerInspector` |
| **Foreign inspector** | An inspector that validates the issues that the browser or a third party reports. | `ForeignInspector` |
| **Server runner** | The part of content governance that runs the server inspectors, in batches. | `ServerRunner` |
| **Foreign runner** | The part of content governance that accepts the issues of a foreign audit and has their inspector validate them ([009](009-foreign-issues-are-bound-to-an-audit.md)). | `ForeignRunner` |
| **Audit** | A run of the inspectors on one thing. The main resource audit and the site audit store their issues; the node audit stores nothing. | |
| **Main resource audit** | The rules of main resources on one main resource: the server rules on its node and its content, and a foreign audit for the foreign rules on its rendered HTML. A contributor starts it from the panel or from a row of the site view ([017](017-the-inspector-decides-the-scope.md)). Its two halves run apart and store their issues under one audit id ([021](021-the-halves-of-an-audit-meet-in-the-store.md)). The API says whether it runs, stored its issues or lost a half ([045](045-the-api-rates-and-the-browser-presents.md)). | `auditPage`, `auditState`, `GqlAuditState`: `RUNNING`, `STORED`, `LOST` |
| **Node audit** | In Content Editor, the server rules of main resources on the draft values of one node, and on the saved content of a main resource. It returns the issues of that node and stores nothing ([008](008-content-editor-audits-draft-values.md), [041](041-a-node-audit-reads-its-types-and-its-main-resource.md)). | `auditNode` |
| **Site audit** | The site rules on the site, such as a valid sitemap or `robots.txt`. It runs no main resource audit ([016](016-issues-are-relevant-until-their-inputs-change.md)), and the site view reads its stored issues ([026](026-the-site-view-reads-the-stored-site-audit.md)). | `auditSite`, `site` |
| **Site view** | The two "Content governance" pages of a site in jContent ([049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md)): **Page overview**, a table of its main resources, one row each with its state, its counts of major and minor issues in each domain and an Audit button ([039](039-the-site-view-is-a-table-of-the-main-resources.md)), and **Site audit**, the stored issues of its site rules. The API filters, sorts, pages and counts the rows ([046](046-the-api-pages-sorts-and-counts-the-main-resources.md)), and a row still holds the issues of every check ([016](016-issues-are-relevant-until-their-inputs-change.md)). | `mainResources` |
| **Failed rule** | A rule that could not run in an audit. It keeps its stored issues, marked as possibly outdated ([020](020-a-rule-that-cannot-run-keeps-its-issues.md)). | `failedRuleUuids`, `RatedIssue.ruleFailed` |
| **Foreign audit** | The part of an audit that runs outside the server, in the browser or at a third party. The server binds it to a token, a user and an expiry, and the browser reports each of its rules as ran or as failed ([009](009-foreign-issues-are-bound-to-an-audit.md)). | `ForeignAudit`, `ranRuleUuids` |
| **Running audit** | A half of a main resource audit that started and has not stored its issues yet. The store keeps one live running audit for each main resource, language and origin, until the issues arrive or it expires ([021](021-the-halves-of-an-audit-meet-in-the-store.md)). It expires at once when a later audit of its origin starts, when the server refuses the issues of its foreign half, or when the store ignores its issues as older, and the store keeps it a day so that its audit reads as lost ([045](045-the-api-rates-and-the-browser-presents.md)). | `RunningAudit`, `IssueStore.expire` |
| **Stamp** | Who ran an audit, from which origin, under which audit id, and when it started ([021](021-the-halves-of-an-audit-meet-in-the-store.md)). | `Stamp` |
| **Issue** | One problem, created by one check of one rule, on one target. A check can create several issues on one target. | `Issue` |
| **Message** | The text of an issue in the interface language. Its inspector writes it from the check and the data of the issue when someone reads it; a stored issue holds no text ([015](015-every-text-is-translated.md)). | `IssueMessages` |
| **Target** | What an issue points to: a node, a property, a language, or an element of the rendered HTML ([007](007-issues-trace-back-to-content.md)). | `Target` |
| **Preview** | The page rendered as a visitor gets it, `/cms/render/default`. The foreign rules run on it ([048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)). | |
| **Edit frame** | The page rendered for Page Builder, `/cms/editframe`, with a marker around each node. It names the node of a foreign issue ([048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)). | `EditFrame`, `parseEditFrame`, `findNodes` |
| **Twin** | The element of the edit frame, without its markers, with the tag, the attributes and the text of an element of the preview, a link of the edit frame read as a link of the preview. A parent of the element finds it when the selector misses ([053](053-a-foreign-issue-finds-the-twin-of-its-element-in-a-parent.md)). | `isTwin`, `matchElement` |
| **Locator** | What points inside a render: `selector` in the preview, `editFrameSelector` in the edit frame ([048](048-a-foreign-issue-finds-its-node-in-the-edit-frame.md)). | `Target.extra`, `Shapes.LOCATOR_KEYS` |
| **Markup** | The element of a foreign issue as the panel shows it: its tags without attributes, on one line, cut with … ([050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md)). The `html` data holds it, and `previous` the markup of the heading before for heading-order. | `markup`, `compactHtml`, `Issue.html`, `Issue.previous` |
| **Subject** | What a server inspector reads: a node, saved or a draft, in one content language. It reads each value when the inspector asks for it. | `Subject`, `NodeSubject`, `DraftSubject` |
| **Measure** | A value that an inspector reports as an issue of a check that is minor by default, such as a page over 1 MB ([011](011-measures-are-minor-issues.md)). | |
| **Relevant**, **outdated**, **not audited** | Whether the stored issues of a main resource still describe it ([016](016-issues-are-relevant-until-their-inputs-change.md)). The API rates it ([045](045-the-api-rates-and-the-browser-presents.md)). | `ContentGovernanceMainResource.state`, `GqlState`: `RELEVANT`, `OUTDATED`, `NOT_AUDITED` |
| **Issue store** | Keeps the current issues, with no history ([013](013-issues-are-the-current-state.md)), the latest stamp of each main resource, language and origin, and an older stamp while it holds the issues of a failed rule ([016](016-issues-are-relevant-until-their-inputs-change.md)), and the running audits ([021](021-the-halves-of-an-audit-meet-in-the-store.md)). | `IssueStore` |
| **Main resource** | What a main resource audit, a row of the site view and the issue store are keyed on: a `jnt:page`, or a node of a type that extends `jmix:mainResource`, such as a news item. A Jahia term. | `mainResourceUuid` |
| **Content language** | The language of the content that a rule inspects. | `language` |
| **Interface language** | The language of the contributor who reads an issue. It can differ from the content language ([015](015-every-text-is-translated.md)). | |
| **Panel** | Where a contributor starts audits and reads issues, in jContent. | part 2 |
| **Editorial frame** | The glossary, target audience and tone of voice of the content. Its violations are issues like the others. | part 3 |

## Words to avoid

| Avoid | Say | Why |
|---|---|---|
| finding, result, diagnostic | issue | One word for one problem; a contributor fixes issues. |
| issue type | rule | A rule creates issues; there is no separate type of issue. |
| category | domain | Jahia already uses categories. |
| level | severity, or scope | "Level" meant both the importance of an issue and the content-, page- or site-level of an audit. |
| runner, lens | inspector | An inspector inspects rules; "runner" now names the server and foreign runners only. |
| browser (for the mechanism) | foreign | The mechanism accepts issues from a browser or a third party. "Browser" names only the browser itself. |
| scan, site scan | site audit | |
| drawer | panel | |
| rule class | rule type | A rule type is a node type. |
| content rule, node rule, page rule | a rule of main resources, server or foreign | The scope is the audit that stores the issues; where a rule runs is the kind of its inspector ([017](017-the-inspector-decides-the-scope.md)). |
| page audit | main resource audit | A main resource audit also runs on a news item or a blog post. The code keeps `auditPage`, `PageAuditReport` and `GqlPageAudit`. |
| sub-rule, criterion | check | A rule has one or many checks. |
| check, live check (for an audit) | audit, node audit | "Check" names what a rule finds. |
