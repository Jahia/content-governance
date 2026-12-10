# 042 — A check reads the fields that the type of the content declares

**Status:** accepted (2026-12-10); closes an open point of [031](031-rich-texts-are-read-on-the-server.md),
verified on Jahia 8.2.2.9 with Digitall and Luxe

## Decision

**Thin content counts every text a contributor writes.** `thinContent` of `readabilityRule` counts the words of
the rich texts, of the texts on several lines, and of the translatable texts on one line: the string
properties that are internationalized and have the default selector, such as `jcr:title`, the `title` of a
Luxe header or the label of a button. `TextFields.singleLine` finds them from the definitions of the types, as
it finds the rich texts ([031](031-rich-texts-are-read-on-the-server.md)).

- The other checks of the rule, reading ease, paragraphs, sentences and sections, still read the rich texts
  and the texts on several lines: a title is no sentence.
- A string with a choice list, a date or a reference is no text: its selector is not the default one.
- The Luxe home counted 48 words, the words of two rich texts and of the meta description; its titles and
  its figures were left out.

**A length check runs where the field exists.** `seoMetadataRule` checks the title of a main resource: `jcr:title`
on a type with `mix:title`, else the primary item of its primary type when it is a string. A Luxe blog post or
estate has no `jcr:title`: its title is the property `title`, which its definition marks `primary`, and the
check reads it. `jcr:description` is checked on a type with `mix:title` or `jmix:description`. A type with no
title and no description gets no length issue, which no contributor could fix: the form has no such field.

## The original

v1 measures both on the page that the server renders (`ReadabilityChecks`, `SeoChecks`). Thin content counts
the words of the `main` element, or of the body without its navigation, header and footer. The title and the
meta description are the `title` element and the `meta` description of the HTML, and `jcr:title` and
`jcr:description` only name the field that the Edit button opens, even on a type that lacks them.

v2 reads the repository for these checks ([031](031-rich-texts-are-read-on-the-server.md)), so the type of
the content tells it which fields exist, where v1 read whatever the template printed.

## Why

- An issue that a contributor cannot fix teaches them to ignore the panel. The type of the content says which
  fields the form shows, so a check that reads a field asks the type first.
- A visitor reads the titles and the short texts of a page as much as its paragraphs. Counting them makes
  `thinContent` measure the page, while the checks of sentences keep to the texts that have sentences.

## Open

- A type with neither `jcr:title` nor a string primary item has no title check. A check of the length of the
  `title` element of the rendered page would cover it; the axe check `document-title` only checks that the
  element exists.
- A translatable string that is no text, such as a CSS class stored per language, counts as words.
