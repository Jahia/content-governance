# 063 — Jahia ships one rule per rule type, and the defaults of the type are the values it ships

**Status:** accepted (2026-12-15); settles the severity of each shipped check, open in
[018](018-a-rule-has-checks.md); revises [018](018-a-rule-has-checks.md): the axe checks span five rule types;
implemented (2026-12-16): 11 group types and 131 checks in the CND, defaults checked by `GroupTypesTest`; the
names revised by [065](065-a-rule-is-a-group-of-checks.md): no suffix

## Decision

- **One rule per rule type.** The first v2 release ships 11 rules, one of each rule type, with 131 checks.
  The appendix lists the value of each check.
- **The defaults of a rule type are the values that Jahia ships.** `definitions.cnd` holds them as the
  defaults of its properties. A contributor who creates a rule, for example after deleting one by mistake,
  gets a form filled in with the values that Jahia verified. A shipped rule sets no value of its own. A test
  checks that the defaults of the CND match the appendix. A patch writes the shipped rules once
  ([066](066-groups-of-checks-live-in-a-tree-of-module-types.md)).
- **The axe checks span five rule types.** The accessibility rule type held 96 checks across several domains,
  in one form. It splits into WCAG A (61 checks), WCAG AA (6) and three rule types for the best practices of
  axe-core, which no WCAG level requires:
  - Accessibility best practices (21): landmarks, ARIA, keyboard, viewport, and the two checks of what axe
    could not test.
  - SEO and GEO best practices (3): the headings, `heading-order`, `page-has-heading-one` and `empty-heading`.
  - Writing best practices (5): the tables, `empty-table-header`, `scope-attr-valid` and `table-duplicate-name`,
    and `image-redundant-alt` and `label-title-only`.
- **Three merges.**
  - SEO metadata, SEO tags and the check `dateModified` of AI search: page become one rule type, SEO
    metadata and tags. It joins checks of content and checks of the HTML, which is accepted.
  - Sitemap and AI search: site become one rule type of the site audit.
  - The two Ecodesign rules, a Minor tier past 1.5 MB and a Major tier past 5 MB, become one rule with a
    Minor and a Major threshold for each measure ([064](064-a-numeric-check-holds-a-minor-and-a-major-threshold.md)).
- **Rules check what visitors get.** Readability and SEO metadata move from the properties of the content
  to the HTML source, which the server renders and reads: the whole rule SEO metadata and tags runs on the
  server. The developer said: "we check what clients actually see, not what they might see."
  Links and Translations still read the content.
- **Out of the first v2 release:**
  - Rich texts: seven of its eight checks repeat axe checks on the same HTML, five of them exactly, and the panel shows both issues.
  - Text pattern: it needs a pattern and properties, so it has no default.
  - Page HTML: `headingH1Multiple` and `pageLanguageMismatch`.
  - AI search: page: `contentInInitialHtml` and its setting `minWords` go; `dateModified` moves to SEO
    metadata and tags.
  - Template labels, which the test site had no rule of.
  - The node audit of Content Editor ([008](008-content-editor-audits-draft-values.md)): a later release
    designs it again, now that groups read the rendered page.
- **Names.** The node types have no suffix since [065](065-a-rule-is-a-group-of-checks.md): `wcagA`, `wcagAA`,
  `a11yBestPractices`, `seoBestPractices`, `writingBestPractices`, `seo` (SEO metadata and tags), `site` (Sitemap
  and AI search), `readability`, `links`, `translations` and `ecodesign`. One inspector serves the five axe node
  types.
- **One autoplay check.** `no-autoplay-audio` of WCAG A and `autoplay` of Ecodesign both report a video or a
  sound that plays on its own. `no-autoplay-audio` is Disabled, and `autoplay` stays Minor.
- **More than one h1 is not an issue.** WCAG and HTML allow several h1, and axe-core has no check for it.
  `page-has-heading-one` still reports a page with none, so Page HTML goes without a gap.
- **Missing translation is Minor.** The test site had disabled it, and the type made it Major.

## The original

The module starts empty and ships no rule. The rules of the test site Digitall were written by hand: 13 rules,
the two Ecodesign tiers among them. The defaults of the CND differ from them on 88 settings, 53 of them in the
accessibility rule.

## Why

A rule type with one shipped rule needs no second place for its values: the defaults of the CND are the values,
and a deleted rule comes back from the form. A form of 96 checks is hard to edit, and its checks belong to
several domains: the headings matter to search engines, the tables to writers.

## Appendix: the shipped rules

The values come from the rules of Digitall on 2026-12-15, with the changes above. A numeric check reads its
thresholds ([064](064-a-numeric-check-holds-a-minor-and-a-major-threshold.md)): "off" means that the level does
not apply.

### WCAG A, 61 checks

- **Major:** `aria-input-field-name`, `aria-tab-name`, `aria-toggle-field-name`, `aria-tooltip-name`, `aria-prohibited-attr`, `aria-required-attr`, `link-in-text-block`, `label`, `select-name`, `nested-interactive`, `html-has-lang`, `html-lang-valid`, `aria-hidden-focus`, `button-name`, `input-button-name`, `link-name`, `marquee`, `duplicate-id-aria`, `p-as-heading`, `definition-list`, `dlitem`, `listitem`, `list`, `table-fake-caption`, `object-alt`, `svg-img-alt`, `video-caption`, `area-alt`, `document-title`, `frame-title-unique`, `frame-title`, `input-image-alt`, `image-alt`, `role-img-alt`, `blink`, `meta-refresh`.
- **Minor:** `aria-conditional-attr`, `aria-valid-attr`, `aria-valid-attr-value`, `aria-command-name`, `aria-meter-name`, `aria-progressbar-name`, `aria-roles`, `aria-required-parent`, `aria-required-children`, `aria-deprecated-role`, `aria-allowed-attr`, `aria-braille-equivalent`, `form-field-multiple-labels`, `frame-focusable-content`, `bypass`, `scrollable-region-focusable`, `html-xml-lang-mismatch`, `summary-name`, `label-content-name-mismatch`, `td-has-header`, `td-headers-attr`, `th-has-data-cells`, `server-side-image-map`.
- **Disabled:** `aria-hidden-body`, `no-autoplay-audio`.

### WCAG AA, 6 checks

- **Major:** `color-contrast`, `valid-lang`.
- **Minor:** `autocomplete-valid`, `meta-viewport`, `css-orientation-lock`, `avoid-inline-spacing`.

### Accessibility best practices, 21 checks

- **Major:** `aria-text`, `accesskeys`, `landmark-no-duplicate-main`, `landmark-main-is-top-level`.
- **Minor:** `aria-dialog-name`, `aria-allowed-role`, `aria-treeitem-name`, `presentation-role-conflict`, `region`, `focus-order-semantics`, `tabindex`, `skip-link`, `landmark-banner-is-top-level`, `landmark-contentinfo-is-top-level`, `landmark-one-main`, `landmark-no-duplicate-banner`, `landmark-no-duplicate-contentinfo`, `landmark-unique`, `meta-viewport-large`.
- **Disabled:** `frame-tested`, `hidden-content`.

### SEO and GEO best practices, 3 checks

- **Major:** `empty-heading`, `page-has-heading-one`.
- **Minor:** `heading-order`.

### Writing best practices, 5 checks

- **Major:** `label-title-only`, `empty-table-header`.
- **Minor:** `table-duplicate-name`, `scope-attr-valid`, `image-redundant-alt`.

### SEO metadata and tags, 11 checks

| Check                                              | Minor | Major |
| -------------------------------------------------- | ----- | ----- |
| Title too short (`titleTooShort`)                  | < 30  | off   |
| Title too long (`titleTooLong`)                    | off   | > 60  |
| Meta description too short (`descriptionTooShort`) | off   | < 50  |
| Meta description too long (`descriptionTooLong`)   | > 160 | off   |

- **Major:** `indexable`, `canonical`, `structuredDataValid`.
- **Minor:** `followLinks`, `openGraph`, `structuredData`, `dateModified`.

### Site: sitemap and AI search, 4 checks

- **Major:** `invalidSitemap`, `robotsPresent`, `namedInRobots`.
- **Minor:** `llmsPresent`.

### Readability, 5 checks

| Check                                            | Minor                      | Major |
| ------------------------------------------------ | -------------------------- | ----- |
| Low reading ease (`flesch`)                      | off                        | < 50  |
| Long paragraphs (`longParagraphs`)               | > 80 words on average      | off   |
| Long sentence (`longSentences`)                  | > 40 words                 | off   |
| Too few words (`thinContent`)                    | < 300 words                | off   |
| Long sections with no heading (`headingOutline`) | > 300 words between two h2 | off   |

### Links, 3 checks

- **Major:** `broken`.
- **Minor:** `hardcodedUrls`, `mixedContent`.
- **Option:** `checkExternalLinks` is `true`.

### Translations, 1 check

- **Minor:** `missingTranslations`.

### Ecodesign, 11 checks

| Check                                      | Minor           | Major           |
| ------------------------------------------ | --------------- | --------------- |
| Page too heavy (`pageWeight`)              | > 1500 KB       | > 5000 KB       |
| Too many requests (`requests`)             | > 100 requests  | > 200 requests  |
| Too many third-party hosts (`thirdParty`)  | > 10 hosts      | > 20 hosts      |
| Too many HTML elements (`domSize`)         | > 1500 elements | > 2500 elements |
| Heavy script or stylesheet (`heavyAssets`) | > 300 KB        | > 500 KB        |
| Too many font files (`webFonts`)           | > 5 font files  | > 10 font files |

- **Minor:** `oversizedImages`, `autoplay`, `imageDimensions`, `lazyLoading`.
- **Disabled:** `imageFormats`.
