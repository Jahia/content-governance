---
page:
  $path: /sites/academy/home/documentation/jahia/8_2/end-user/optional-features/using-content-governance
  "jcr:title": Using content governance
  "j:templateName": documentation
  "j:workInProgressStatus": ALL_CONTENT
content:
  $subpath: document-area/content
---

Content governance checks your pages and lists what to improve in the writing, the SEO, the accessibility and the performance. For example, it reports a title that is too long for search engines, and you correct it from the same panel.

An audit gives advice only, and it never blocks a publication.

## Run an audit

1. In jContent, open a page, or a content item that has its own page, such as a news article.
2. Click **Content governance** in the toolbar. The panel opens beside the page.
3. Click **Audit**, and keep the page open until the audit ends. You need the right to edit the page.

The audit checks the preview of the page in the current language, so it includes your unpublished changes. Jahia stores the result, and everyone who can open the page sees the same issues. To check another language, change the language in jContent and run a new audit.

## Read the panel

![The content governance panel beside a page, with the issues grouped by content](images/en/panel-by-content.png)

The top of the panel shows the number of issues, and the date and author of the last audit. Each issue has one of two levels:

- **Major** (red): you must fix the issue.
- **Minor** (yellow): a fix is nice to have.

Two buttons change how the panel groups the issues:

- **By content** lists each content item of the page, with the most major issues first. Select **Preserve page order** to follow the order of the page instead.
- **By check** lists the type of problem, such as "Title too long", in one tab for each domain.

## The four domains

![The By check view, with one tab for each domain](images/en/panel-by-check.png)

| Domain | What it covers | Example of an issue |
| --- | --- | --- |
| Writing | Readability and translations | A sentence has more than 40 words. |
| SEO & GEO | What search engines and AI assistants read | The title has more than 60 characters. |
| Accessibility | The WCAG A and AA criteria, and best practices | An image has no alternative text. |
| Performance | Links, page weight and images | A link is broken. |

Your administrator can [change the checks and their limits](/cms/{mode}/{lang}/sites/academy/home/documentation/jahia/8_2/end-user/optional-features/configuring-content-governance.html), so your site can show other domains or values.

## Find an issue in the page

![An issue in the panel, and the matching text framed in the page](images/en/show-in-page.png)

Move the mouse over an issue to frame the matching element in the page. If the element is out of view, click **Show** to scroll to it.

Some issues have no **Show** button, because they concern the whole page or something that is missing. A missing translation is one example.

## Fix an issue

In this example, the title of a news article has 71 characters and the limit is 60.

1. Move the mouse over the issue and click **Edit**. In the **By content** view, **Edit** is at the top of each content item.
2. Correct the content. Here, shorten the title.
3. Click **Save** and close the editor.
4. Click **Audit again**. The issue is no longer in the list.

![The editor of the news article, with a shorter title](images/en/edit-title.png)

Some issues come from the template of the site, not from your content. Examples are the color of a menu, or a logo with no size. Send these issues to your web team.

## Know if an audit is up to date

- **Audited**: nothing changed since the last audit.
- **Outdated**: the content or the checks changed after the last audit. The panel still shows the previous issues, so click **Audit again** to update them.
- **Not audited**: no audit exists for this page in this language.

The panel shows a label only when the audit is outdated. The **Pages** view shows all three.

## Follow the whole site

![The Pages view, with the state and the issues of each page](images/en/site-pages.png)

In jContent, open **Additional** > **Content governance** > **Pages**. The table lists every page with its state and its issues in each domain. Click a column header to sort the table, for example to start with accessibility.

**Audit all pages** audits, one by one, the pages that are outdated or not audited. Keep this view open until the end, because the audit stops when you leave it.

**Site audit**, in the same menu, checks the files that search engines and AI assistants read: the sitemap, `robots.txt` and `llms.txt`.

## Solve common problems

| What you see | What to do |
| --- | --- |
| The **Content governance** button is missing. | Open a page, not a folder. If the button is still missing, ask your administrator to enable the module on the site. |
| "Audit incomplete" | Some checks did not run, and their previous issues stay in the list. Click **Audit again**. |
| "Not found in Page Builder" | Open the page in Page Builder. If the message stays, run a new audit. |
| "An audit started by … is running" | Wait. The panel refreshes when the audit of your colleague ends. |
