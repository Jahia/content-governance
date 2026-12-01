package org.jahia.pm.modules.contentgovernance.headings;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.util.ArrayList;
import java.util.List;

/**
 * The checks of each {@link HeadingRule} on rendered HTML.
 *
 * <p>Thread-safety: stateless.</p>
 */
public final class Headings {

    /** The most findings that one run gives, every rule together. */
    public static final int MAX_FINDINGS = 50;
    private static final int SNIPPET_CHARS = 160;

    private Headings() {
    }

    /**
     * One heading that breaks a rule.
     *
     * @param rule    the rule that the heading breaks
     * @param element the opening tag of the heading, without its content, cut at 160 characters
     * @param locator a CSS selector of the heading in the HTML, or null
     */
    public record Found(HeadingRule rule, String element, String locator) {
    }

    /**
     * @param html      the rendered HTML, of a whole page or of one content item
     * @param wholePage false for one content item: a rule of the whole page, such as one h1, does not run on it
     * @return the findings, in the order of the headings, at most {@link #MAX_FINDINGS}
     */
    public static List<Found> check(Document html, boolean wholePage) {
        List<Found> found = new ArrayList<>();
        Elements headings = html.select("h1, h2, h3, h4, h5, h6");
        int h1 = 0;
        int previous = 0;
        for (Element heading : headings) {
            int level = heading.tagName().charAt(1) - '0';
            if (level == 1) {
                h1++;
            }
            if (previous > 0 && level > previous + 1) {
                add(found, HeadingRule.LEVEL_SKIPPED, heading, wholePage);
            }
            if (heading.text().isBlank() && heading.select("img[alt]").isEmpty()) {
                add(found, HeadingRule.EMPTY, heading, wholePage);
            }
            previous = level;
        }
        if (h1 == 0 && !headings.isEmpty()) {
            add(found, HeadingRule.H1_MISSING, headings.first(), wholePage);
        } else if (h1 > 1) {
            add(found, HeadingRule.H1_MULTIPLE, html.select("h1").get(1), wholePage);
        }
        return found;
    }

    private static void add(List<Found> found, HeadingRule rule, Element heading, boolean wholePage) {
        if (found.size() >= MAX_FINDINGS || (rule.wholePage() && !wholePage)) {
            return;
        }
        String snippet = heading.clone().empty().outerHtml();
        if (snippet.length() > SNIPPET_CHARS) {
            snippet = snippet.substring(0, SNIPPET_CHARS) + "…";
        }
        found.add(new Found(rule, snippet, locatorOf(heading)));
    }

    /** A CSS selector of the heading, which the drawer marks in its preview. */
    private static String locatorOf(Element heading) {
        try {
            return heading.cssSelector();
        } catch (RuntimeException e) {
            // jsoup refuses some ids and class names: the finding then has no place to mark
            return null;
        }
    }
}
