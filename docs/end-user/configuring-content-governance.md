---
page:
  $path: /sites/academy/home/documentation/jahia/8_2/end-user/optional-features/configuring-content-governance
  "jcr:title": Configuring content governance
  "j:templateName": documentation
  "j:workInProgressStatus": ALL_CONTENT
content:
  $subpath: document-area/content
---

Content governance comes with 131 checks that work without any configuration. This page shows how to change them, for example to accept longer titles, and lists their default values.

## How the checks are organized

![The SEO & GEO domain in the content folders of the system site](images/en/checks-folder.png)

A **check** finds one type of problem, such as "Title too long". Checks of the same topic are in one **group of checks**, and each group is in a **domain**, which is a tab in the panel.

The groups are content items in the system site. To find them, open **jContent**, select **System Site**, then open **Content Folders** > **contents** > **Content governance**. You need the right to edit this content.

## Change a check

![The two limits of the check Title too long](images/en/check-limits.png)

In this example, you accept titles of up to 70 characters.

1. In **Page-level checks** > **SEO & GEO**, right-click **SEO metadata and tags** and click **Edit**.
2. Under **Title too long**, replace 60 with 70 in **Major past, in characters**.
3. Click **Save**. You do not need to publish the group.

A check with a number has a minor limit and a major limit, and an empty field turns that level off. The other checks have a list with three values: **Major**, **Minor** and **Disabled**.

## What happens after a change

The new values apply at once to the issues that Jahia already stored. For example, if you disable a check, its issues disappear from the panel.

The audits of the sites that use the group become **Outdated**. A stricter limit, or a check that you enable, can find new issues only in a new audit. To update a whole site, use [**Audit all pages**](/cms/{mode}/{lang}/sites/academy/home/documentation/jahia/8_2/end-user/optional-features/using-content-governance.html).

## Choose the sites

![The Excluded sites field with Digitall selected](images/en/excluded-sites.png)

A group applies to every site, including the sites that you create later. To remove a site, select it in the **Excluded sites** field of the group.

To give one site its own values:

1. Copy the group and paste it in the same domain.
2. Edit the copy. Change its title and its values, and exclude all the other sites.
3. Edit the original group, and exclude the site that uses the copy.

When you create a new site, exclude it from the copy too. If two groups with the same checks apply to a site, the panel shows each issue twice.

## Add, move or delete a group

- **Add**: open a domain and click **New content**. The form of the new group contains the default values, so you can also use it to replace a group that you deleted.
- **Move**: cut the group and paste it in another domain. Its issues then show in the tab of that domain.
- **Delete**: the checks of the group stop on every site. To stop one check only, disable it instead.

An upgrade of the module never changes your groups. To add a check that does not exist yet, see [Creating content governance checks](/cms/{mode}/{lang}/sites/academy/home/documentation/jahia/8_2/developer/optional-features/creating-content-governance-checks.html).

:::warning
When you disable the module on a site, Jahia can also delete the content of the module. On the system site, this deletes all the groups, and the default groups do not come back.
:::

## Default checks

### Writing

| Group | Check | Default |
| --- | --- | --- |
| Readability | Low reading ease | Major below 50 out of 100 |
| Readability | Long paragraphs, on average | Minor above 80 words |
| Readability | Long sentence | Minor above 40 words |
| Readability | Too few words | Minor below 300 words |
| Readability | Long sections with no heading | Minor above 300 words |
| Translations | Missing translation | Minor |
| Writing best practices | Table header without text | Major |
| Writing best practices | Form element without a visible label | Major |
| Writing best practices | Alternative text repeated as text | Minor |
| Writing best practices | Same table summary and caption | Minor |
| Writing best practices | Incorrect scope attribute in a table | Minor |

### SEO & GEO

| Group | Check | Default |
| --- | --- | --- |
| SEO metadata and tags | Title too short | Minor below 30 characters |
| SEO metadata and tags | Title too long | Major above 60 characters |
| SEO metadata and tags | Meta description too short | Major below 50 characters |
| SEO metadata and tags | Meta description too long | Minor above 160 characters |
| SEO metadata and tags | Page not indexable (noindex) | Major |
| SEO metadata and tags | No canonical URL | Major |
| SEO metadata and tags | Invalid structured data | Major |
| SEO metadata and tags | Links not followed (nofollow) | Minor |
| SEO metadata and tags | Missing Open Graph tags | Minor |
| SEO metadata and tags | No structured data | Minor |
| SEO metadata and tags | No modification date | Minor |
| SEO best practices | Empty heading | Major |
| SEO best practices | No level-one heading | Major |
| SEO best practices | Heading level skipped | Minor |

### Performance

| Group | Check | Default |
| --- | --- | --- |
| Links | Broken link | Major |
| Links | Typed address of a page of the site | Minor |
| Links | Link or file in http:// | Minor |
| Ecodesign | Page too heavy | Minor above 1,500 KB, major above 5,000 KB |
| Ecodesign | Too many requests | Minor above 100, major above 200 |
| Ecodesign | Too many third-party hosts | Minor above 10, major above 20 |
| Ecodesign | Too many HTML elements | Minor above 1,500, major above 2,500 |
| Ecodesign | Heavy script or stylesheet | Minor above 300 KB, major above 500 KB |
| Ecodesign | Too many font files | Minor above 5, major above 10 |
| Ecodesign | Image larger than shown | Minor |
| Ecodesign | Image with no width or height | Minor |
| Ecodesign | Image below the fold not loaded lazily | Minor |
| Ecodesign | Video or sound that plays on its own | Minor |
| Ecodesign | Image not in WebP or AVIF | Disabled |

The **Links** group also tests the links to other sites. If this makes your audits too slow, clear **Check external links** in the group.

### Accessibility

These 88 checks come from the [axe-core](https://github.com/dequelabs/axe-core/blob/develop/doc/rule-descriptions.md) library. The table shows how many checks each group has for each topic. By default, 42 checks are major, 42 are minor and 4 are disabled.

| Topic | WCAG A | WCAG AA | Best practices | Example of a check |
| --- | --- | --- | --- | --- |
| Text alternatives | 11 | | | An image has alternative text. |
| ARIA | 19 | | 5 | An element uses valid ARIA attributes. |
| Names and roles | 5 | | | A button has a text. |
| Forms | 3 | 1 | | A form element has a label. |
| Keyboard | 4 | | 5 | The user can skip repeated blocks. |
| Semantics | 2 | | 8 | A page has only one main landmark. |
| Structure | 4 | 2 | 2 | A list contains only list items. |
| Tables | 4 | | | A header cell refers to data cells. |
| Language | 3 | 1 | | The page declares its language. |
| Color | 1 | 1 | | The text has enough contrast. |
| Time and media | 3 | | | The page does not refresh by itself. |
| Parsing | 2 | | | The IDs that labels use are unique. |
| Sensory cues | | 1 | 1 | The user can zoom in the page. |

### Site audit

The **Sitemap and AI search** group is in **Site-level checks**. It runs only in the site audit.

| Check | Default |
| --- | --- |
| Missing or invalid sitemap | Major |
| No robots.txt | Major |
| No AI crawler in robots.txt | Major |
| No llms.txt | Minor |
