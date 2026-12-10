# 041 — A node audit reads the types of its draft, and the content of a main resource

**Status:** accepted (2026-12-10); revises [008](008-content-editor-audits-draft-values.md) and closes two open
points of [031](031-rich-texts-are-read-on-the-server.md), verified on Jahia 8.2.2.9 with Digitall

## Decision

**The types of a draft.** A draft answers `jcr:primaryType` and `jcr:mixinTypes` as a saved node does:

- `jcr:primaryType` is the type that Content Editor sends for a new node, and the saved value otherwise.
- `jcr:mixinTypes` is the saved list with the mixins that the form adds.
- A draft value of the form still comes first.

`TextFields` finds the rich texts and the texts on several lines from these two values
([031](031-rich-texts-are-read-on-the-server.md)), so the node audit of a new rich text now runs the checks of
`richTextRule`, `readabilityRule` and `linksRule`. Before, `auditNode` on a new `jnt:bigText` returned the
regexp issues and no `imageAltMissing`.

**A main resource and its content.** The node audit of a saved main resource reads the draft, then the saved
content of the main resource, as the main resource audit collects it: its children that are content, down to
the next main resource. It returns the issues of the node only, the draft or the new node, and drops the
issues of the other subjects.

- A check of the whole main resource, such as `thinContent` or `headingOutline`, counts the words of the
  page. Before, the node audit of the Digitall About page reported "The page has 0 words".
- A check of one field, such as a regexp rule on a text of the page, reports nothing in the form of the page:
  the form of that text reports it.
- The node audit of a new main resource reads its draft alone, since it has no content yet.
- The node audit of a content that is no main resource reads its draft alone: an issue of the whole page
  targets the page, not the node of the form.

## The original

v1 has no audit of a form in Content Editor ([008](008-content-editor-audits-draft-values.md)), so it has
neither case.

## Why

- A subject answers what an inspector asks of a node. The types of the node are values like the others, and
  `TextFields` reads them from the subject, so a draft that lacks them hides its rich texts.
- The form of a page shows the issues of the page. A count of the words of the page that skips its content is
  false, and the issues of the other contents belong to their own forms.
- Filtering by the node of the form keeps the node audit a view of one node, as before, with no change to an
  inspector.

## Open

- The node audit of a page reads the saved content, not the drafts of other forms open at the same time.
- Content Editor does not run the node audit yet: only the GraphQL query `auditNode` does.
