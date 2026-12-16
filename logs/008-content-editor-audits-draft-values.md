# 008 — Content Editor audits draft values through a server query (deferred)

**Status:** accepted (2026-12-04), revised (2026-12-09, 2026-12-10); verified on Jahia 8.2.2.9 with Digitall;
deferred by [063](063-jahia-ships-one-rule-per-rule-type.md) and
[069](069-the-first-v2-release-is-a-prototype-whose-data-model-must-last.md): the node audit leaves the first v2
release for a later one, which designs it again now that groups read the rendered page; merges 041 (2026-12-16)

## Decision

Content Editor sends the draft values of the form to a GraphQL query with no side effect, and a node audit runs
the server groups of main resources ([019](019-a-rule-type-is-a-node-type-and-an-inspector.md)) on the server.
Server inspectors are side-effect free, so they run on content that is not saved yet, and the node audit stores
nothing. An inspector reads a draft as it reads a saved node: the saved node, with the draft values on top. Each
inspector has one implementation. AI groups there run on demand or debounced, because each call costs money.

**The types of a draft.** A draft answers `jcr:primaryType` and `jcr:mixinTypes` as a saved node does:

- `jcr:primaryType` is the type that Content Editor sends for a new node, and the saved value otherwise.
- `jcr:mixinTypes` is the saved list with the mixins that the form adds.
- A draft value of the form still comes first.

**A main resource and its content.** The node audit of a saved main resource reads the draft, then the saved
content of the main resource, as the main resource audit collects it: its children that are content, down to the
next main resource. It returns the issues of the node only, the draft or the new node, and drops the issues of the
other subjects.

- A check of the whole main resource counts the words of the page, not of the form alone.
- A check of one field reports nothing in the form of the page: the form of that field reports it.
- The node audit of a new main resource reads its draft alone, since it has no content yet.
- The node audit of a content that is no main resource reads its draft alone: an issue of the whole page targets
  the page, not the node of the form.

Open:

- The node audit of a page reads the saved content, not the drafts of other forms open at the same time.
- Content Editor never ran the node audit: only the GraphQL query `auditNode` did, and the first v2 release has
  none.

## The original

The compliance part of v1 checks saved content when its section opens. The v1 panel works on a page, and has no
audit of a form in Content Editor.

## Why

One implementation per inspector, and one regex dialect: Java and JavaScript regexes differ, so the same group run
in both places could create different issues. A subject answers what an inspector asks of a node, so a draft that
lacks its types hides its rich texts. The form of a page shows the issues of the page, and the issues of the other
contents belong to their own forms.
