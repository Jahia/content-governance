# 060 — An issue reads the same in both views

**Status:** accepted (2026-12-11), implemented (2026-12-11); revises
[035](035-issues-group-by-content-or-by-rule-major-first.md),
[038](038-the-panel-docks-and-points-to-the-content-of-an-issue.md),
[049](049-by-content-groups-by-node-and-the-site-view-is-two-pages.md),
[050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md) and
[051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md); revised by
[061](061-the-head-of-an-issue-carries-its-severity.md): the rule is plain text, not a badge, and the top line takes the color of the severity

## Decision

An issue has the same shape in By check and in By content: a top line that says where it is, with its buttons at
the right, then its message, then its markup. Each view leaves out what the head of its group already says.

- **In By check**, the top line names the node of the issue: the icon of its type, its name, then `›` and the
  label of the property when the issue has one, the separator that the badge of a rule uses between a domain
  and a rule. An issue always names a node: the main resource when it has no other, with the icon of its type.
  The buttons of the node, Edit and Show, sit at the right of that line.
- **In By content**, the top line keeps the badge of the domain and the rule, with Show at the right. Since
  [061](061-the-head-of-an-issue-carries-its-severity.md), the domain and the rule are plain text. The label
  of the property moves to the start of the message, as in "Body: A data table has no header row of th cells".
- **Show in the page reads "Show"**, with its eye icon. Its accessible name stays "Show in the page", and its
  title the selector it tries first ([050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md)).
  The note of a hidden element ([051](051-show-in-the-page-marks-an-element-or-the-container-that-hides-it.md))
  follows the line of the button.
- **A long sentence is quoted by its ends.** A message that quotes a sentence of more than 10 words shows its
  first 4 words and its last 4, joined by `…`: "Sharing truthful media about … protecting our natural
  resources." The data of the issue keeps the whole sentence.

## Implemented (2026-12-11)

- **The top line.** `IssueItem` (`issues/IssueList.tsx`) starts with a line, its buttons at its right end. In
  By check, `NodePlace` shows the icon of the type and the name of the node of the issue, else of the main
  resource, then `›` and the label of the property: "About › Title", "Vision". Edit and Show follow. In By
  content, the line holds the badge of the domain and the rule, then Show for an issue of an element. Since
  [061](061-the-head-of-an-issue-carries-its-severity.md), the domain and the rule are plain text.
- **The message.** In By content, the label of the property starts it (`issues.fieldMessage`):
  "Text: Forbidden term "leading"". In French, the template `{{field}} : {{message}}` puts a space before
  the colon.
- **Show.** `ShowButton` reads "Show", in French "Montrer" (`issues.show`), with `aria-label` "Show in the
  page" (`issues.highlight`) and the selector as its title. `MarkNote` shows the note of a hidden element, or
  of an element not found, on the line under the top line. In the head of a group, `GroupActions` puts it on a
  line of its own under Edit and Show.
- **The quote, in the message only.** `ReadabilityInspector.messages()` shortens the data `sentence` of the
  issue before `BundleMessages` fills the template of `longSentences`. `Text.byItsEnds(sentence, 10, 4)` keeps
  a sentence of 10 words or fewer, as `Text.wordCount` counts them, and otherwise joins its first 4 and its
  last 4 pieces between spaces with `…`. The API writes the message at each read (`GqlIssue.message`), so
  the panel, Site audit and Content Editor read the same quote, a stored issue reads it with no new audit, and
  the data keeps the sentence. The browser cannot do it: it receives the message filled, and cannot tell the
  sentence from the template.
- **The whole sentence.** The data kept a sentence up to 200 characters, then cut it with `…`: 4 of the 5 long
  sentences of About were cut, and their quote ended on the cut, such as "Digitall came to be … company to make
  ke…". `ReadabilityInspector` keeps it up to 2,000 characters (`MAX_SENTENCE`), the bound of the markup of an
  issue ([050](050-the-markup-of-an-issue-is-short-and-a-box-marks-its-element.md)).
- **Tests.** `ReadabilityInspectorTest`: a sentence of 40 words and 212 characters, whole in the data, quoted
  by its ends in English and in French; `Text.byItsEnds` keeps 10 words and shortens 11.

Measured on 2026-12-11 on Jahia 8.2.2 and jContent 3.8.2, from the panel docked at 560 pixels in a window of
1,600 pixels, after an audit from the panel:

- Digitall About, By check, Writing: each of the 11 lines names its node on its top line, with the icon of its
  type, and has Edit at its right. The 2 lines of the main resource read "About › Title" and "About", and have
  no Show; the 9 others have Show. The 5 long sentences read, for example, "A sentence has 41 words, more than
  25: "Digitall came to be … from a larger perspective."", their data 133 to 251 characters long.
- Digitall About, By content: the issues of a property read "Text: …", "Title: …" and "Description: …"; each
  axe issue has Show at the right of its badge (its rule, since [061](061-the-head-of-an-issue-carries-its-severity.md)).
- Corporate Responsibility quotes "Sharing truthful media about … protecting our natural resources.".
- Digitall home: the Show of the "more" caret of the collapsed menu marks the container of the header in the
  warning color, and the note "Not directly visible, but contained within the highlighted element." shows
  under the line of the button.

Open:

- Site audit keeps its line under the message, with the node and the property of a site issue: it has one
  view, grouped by rule.
- A sentence of more than 2,000 characters keeps a cut, and its quote ends on it. An issue stored before
  keeps its cut of 200 characters until the next audit.

The scripts and the screenshots are in `scratchpad/cg2-059/` of the Cortex harness, outside this repository.

## The original

A finding of v1 is a card (`FindingCard`, `ResultCard`): its chips, its title and its detail, then its
occurrences, with its actions in a menu at the top right of the card.

## Why

- The two views showed one issue in two shapes: By check named the node under the message, By content named the
  property beside the badge. The same shape lets the eye find the same thing at the same place.
- A sentence quoted whole made the message longer than the paragraph it points to; its ends are enough to find
  it in the text.
- "Show in the page" took a line of its own under each issue.
