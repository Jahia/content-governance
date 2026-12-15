package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.rule;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

class SitemapInspectorTest {

    private final Rule rule = rule(
            "sitemap", new SitemapInspector(), Map.of(SitemapInspector.INVALID_SITEMAP, new Fixed(MAJOR)), Map.of());
    private final Subject site =
            subject("site", Set.of("jnt:virtualsite"), Map.of("sitemapIndexURL", List.of("https://example.org/dx/")));

    private static List<Issue> inspect(SitemapInspector.Fetcher fetcher, Rule rule, Subject site) {
        return new SitemapInspector(fetcher).inspect(List.of(rule), List.of(site));
    }

    @Test
    void passesOnASitemapOrASitemapIndex() {
        assertTrue(inspect(url -> new SitemapInspector.Fetched(200, "<?xml version=\"1.0\"?><urlset/>"), rule, site)
                .isEmpty());
        assertTrue(inspect(url -> new SitemapInspector.Fetched(200, "<sitemapindex/>"), rule, site)
                .isEmpty());
    }

    @Test
    void asksTheSitemapIndexUnderTheRootUrlOfTheSitemapModule() {
        List<String> asked = new ArrayList<>();
        inspect(
                url -> {
                    asked.add(url);
                    return new SitemapInspector.Fetched(404, "");
                },
                rule,
                site);

        assertEquals(List.of("https://example.org/dx/sitemap.xml"), asked);
    }

    @Test
    void reportsAnErrorStatusAPageThatIsNoSitemapAndNoAnswer() {
        assertEquals(
                Map.of("problem", "status", "status", "404", "url", "https://example.org/dx/sitemap.xml"),
                inspect(url -> new SitemapInspector.Fetched(404, ""), rule, site)
                        .get(0)
                        .data());
        assertEquals(
                "notSitemap",
                inspect(url -> new SitemapInspector.Fetched(200, "<html>Not found</html>"), rule, site)
                        .get(0)
                        .data()
                        .get("problem"));
        assertEquals(
                "unreachable",
                inspect(
                                url -> {
                                    throw new IOException("refused");
                                },
                                rule,
                                site)
                        .get(0)
                        .data()
                        .get("problem"));
    }

    @Test
    void writesItsMessageInTheInterfaceLanguageAndFallsBackToEnglish() {
        Issue issue = inspect(url -> new SitemapInspector.Fetched(404, ""), rule, site)
                .get(0);
        IssueMessages messages = new SitemapInspector().messages();

        assertEquals(
                "The sitemap at https://example.org/dx/sitemap.xml answers HTTP 404.",
                messages.message(issue, Locale.ENGLISH));
        assertEquals(
                "Le plan du site https://example.org/dx/sitemap.xml répond HTTP 404.",
                messages.message(issue, Locale.FRANCE));
        assertEquals(messages.message(issue, Locale.ENGLISH), messages.message(issue, Locale.GERMAN));
    }

    @Test
    void reportsASiteWithoutASitemapUrlWithoutAskingAnything() {
        Subject unset = subject("site", Set.of("jnt:virtualsite"), Map.of());

        List<Issue> issues = inspect(
                url -> {
                    throw new AssertionError(url);
                },
                rule,
                unset);

        assertEquals(Map.of("problem", "noUrl"), issues.get(0).data());
    }

    @Test
    void readsOnlyAnHttpOrHttpsRootUrl() {
        assertEquals("http://example.org/sitemap.xml", SitemapInspector.url(" http://example.org "));
        assertEquals(
                "https://example.org/sites/digitall/sitemap.xml",
                SitemapInspector.url("https://example.org/sites/digitall"));
        assertNull(SitemapInspector.url(""));
        assertNull(SitemapInspector.url("example.org"));
        assertNull(SitemapInspector.url("file:///etc/passwd"));
        assertNull(SitemapInspector.url("https://exa mple.org"));
    }

    @Test
    void targetsTheSiteNode() {
        Issue issue = inspect(url -> new SitemapInspector.Fetched(500, ""), rule, site)
                .get(0);

        assertEquals("site", issue.target().nodeUuid());
        assertNull(issue.target().property());
    }
}
