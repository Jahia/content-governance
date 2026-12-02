---
# Allowed version bumps: patch, minor, major
content-governance: minor
---

Improved the Open Graph and structured data feedback of the drawer, which now names each problem in words, such as "The page has no og:image tag".

- **Open Graph tags** also checks `og:description`, `og:type`, an absolute `og:url` that is not a preview URL, and whole numbers for the size of the image.
- **Valid structured data** also reports a JSON-LD block that lacks a property that search engines require for its type, such as a Product with no offers.
- The new rule **Each tag written once** reports a tag that the page writes twice, such as an `og:title` from both a template and a module.
- The new rule **Metadata that agree** reports `og:type`, `og:title` or `og:url` that disagree with the JSON-LD block or the canonical link.
- The sharing preview and every address of the drawer open on the host of jContent, never on `localhost`.
- The Score section no longer repeats the cards that another section shows, a section with a finding no longer says "Nothing to improve", and the banner of the rules on demand shows after the findings that ran.
