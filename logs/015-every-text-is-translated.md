# 015 — Every text a contributor reads is translated

**Status:** principle accepted (2026-12-07); messages implemented on 2026-12-08, the rest open; revised by
[055](055-the-title-of-a-rule-says-what-to-do.md): a rule has no advice

## Decision

Every text that content governance shows a contributor comes in the language of their interface, whoever
provides it:

- **Jahia-provided rules.** Their labels, advice and messages ship in two languages or more. Since
  [055](055-the-title-of-a-rule-says-what-to-do.md), a rule has no advice.
- **Contributor-provided rules.** A contributor writes a rule in the language of their interface. Another
  contributor sees it in their own language when a translation exists, and otherwise in the language it was
  written in, never empty.
- **Extensions.** An inspector from another module, such as the AI inspectors of ai-assistant, ships its
  own translations. It gets the same means as a built-in inspector (constraint 8).

The content language, which a rule inspects, and the interface language, in which a contributor reads an
issue, are two different languages. An audit is stored once and read by contributors in every language, so a
stored issue holds no text in one language: its text is resolved when it is read, in the language of the
reader.
A value taken from the content, such as a matched term, is content and is never translated.

An issue holds no text. It holds the id of its check ([018](018-a-rule-has-checks.md)) and its data, the
values that its text needs, such as a length and its limit. The inspector provides the messages: one per
check, in the resource bundles of its module, with `{name}` placeholders that the data of the issue fills.
The text is written when the issue is read, in the interface language that the reader gives. When the
inspector has no text in that language, the reader gets the English one, and the key of the message when there
is none: the id of the check, followed by the problem of the issue when it has one, such as `match.missing`
([018](018-a-rule-has-checks.md)). A new language in a later version of a module reaches every stored issue, since the messages are
code, not content.

A text that a browser or a third party writes in one language, such as the failure summary of axe-core, is
not kept. The prototype ships every message in English and French.

A rule no longer carries its label and its advice, so rules load once for every language. How the panel
reads them in the interface language, with a fallback, is open.

Open:

- How a language added in a later version reaches the labels and the advice of the Jahia-provided rules already
  seeded, since an upgrade never changes an existing rule
  ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)). Since
  [055](055-the-title-of-a-rule-says-what-to-do.md), the title only: a rule has no advice.
- jContent edits a translation in a language of the system site, which can differ from the language of the
  contributor's interface ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)).
- The explanation that an AI rule writes is free text in one language (part 3).

## The original

The texts of a rule are internationalized properties: `label`, `advice`, `title` (one line per plural form)
and `valueLabels`. The interface ships in English, French, German and Spanish, as `javascript/locales/*.json`
and `resources/content-governance*.properties`.

## Why

Jahia customers have contributors who work in different languages on the same sites and the same rules.
Constraint 3 asks that contributing a rule is easy, and constraint 8 that an extension can do what a built-in
inspector does: both hold only if a contributor and an extension can provide texts that every reader can use.
