# 031 — Rich texts are read on the server, with a small HTML parser

**Status:** accepted (2026-12-10)

## Decision

The checks on the content that a contributor writes read the stored rich texts on the server:
`richTextRule` (images, links, frames, tables, headings and ids), `readabilityRule` and `linksRule`.

- A rich text is a property whose definition in the CND has the selector `RICHTEXT`. A multi-line text has
  the selector `TEXTAREA`. `TextFields` finds them from `jcr:primaryType` and `jcr:mixinTypes` through
  `NodeTypeRegistry`, so a check needs no list of property names.
- `Html` is a tolerant HTML parser of about 300 lines. It closes the elements that HTML closes implicitly,
  decodes the entities, keeps `script`, `style`, `textarea` and `title` as raw text, and splits a text into
  blocks: paragraphs, headings, list items and cells.
- An issue targets the property of the subject in its language, so the panel points to the field.
- `readabilityRule` scores reading ease with the formula of the language: English, French, German, Spanish,
  Italian, Dutch or Portuguese. It skips a text under 30 words and a language with no formula.

## The original

In v1, these checks are rules of the accessibility, readability and links families, each with its own runner.

## Why

- A contributor fixes a field, so an issue on the field says where to act. The server reads the field even
  when the page does not show it.
- The module has neither jsoup nor Jericho. Adding a library means the third-party library process, and
  the checks need only elements, attributes and text.

## Open

- Settled by [041](041-a-node-audit-reads-its-types-and-its-main-resource.md): a draft gives its node types,
  and the node audit of a page reads its content. The main resource audit already read the content children
  of a page; [042](042-a-check-reads-the-fields-that-the-type-declares.md) adds the texts on one line to
  `thinContent`.
- `headingOutline` counts `h2` headings in rich texts only.
