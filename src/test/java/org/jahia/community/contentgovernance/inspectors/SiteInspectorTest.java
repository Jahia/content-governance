package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.api.Severity.MINOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

class SiteInspectorTest {

    private final CheckGroup sitemapGroup =
            group("sitemap", new SiteInspector(), Map.of(SiteInspector.INVALID_SITEMAP, new Fixed(MAJOR)), Map.of());
    private final Subject sitemapSite =
            subject("site", Set.of("jnt:virtualsite"), Map.of("sitemapIndexURL", List.of("https://example.org/dx/")));

    private static List<Issue> inspect(SiteInspector.Fetcher fetcher, CheckGroup group, Subject site) {
        return new SiteInspector(fetcher).inspect(List.of(group), List.of(site));
    }

    @Test
    void passesOnASitemapOrASitemapIndex() {
        assertTrue(inspect(
                        url -> new SiteInspector.Fetched(200, "<?xml version=\"1.0\"?><urlset/>"),
                        sitemapGroup,
                        sitemapSite)
                .isEmpty());
        assertTrue(inspect(url -> new SiteInspector.Fetched(200, "<sitemapindex/>"), sitemapGroup, sitemapSite)
                .isEmpty());
    }

    @Test
    void asksTheSitemapIndexUnderTheRootUrlOfTheSitemapModule() {
        List<String> asked = new ArrayList<>();
        inspect(
                url -> {
                    asked.add(url);
                    return new SiteInspector.Fetched(404, "");
                },
                sitemapGroup,
                sitemapSite);

        assertEquals(List.of("https://example.org/dx/sitemap.xml"), asked);
    }

    @Test
    void reportsAnErrorStatusAPageThatIsNoSitemapAndNoAnswer() {
        assertEquals(
                Map.of("problem", "status", "status", "404", "url", "https://example.org/dx/sitemap.xml"),
                inspect(url -> new SiteInspector.Fetched(404, ""), sitemapGroup, sitemapSite)
                        .get(0)
                        .data());
        assertEquals(
                "notSitemap",
                inspect(url -> new SiteInspector.Fetched(200, "<html>Not found</html>"), sitemapGroup, sitemapSite)
                        .get(0)
                        .data()
                        .get("problem"));
        assertEquals(
                "unreachable",
                inspect(
                                url -> {
                                    throw new IOException("refused");
                                },
                                sitemapGroup,
                                sitemapSite)
                        .get(0)
                        .data()
                        .get("problem"));
    }

    @Test
    void writesItsMessageInTheInterfaceLanguageAndFallsBackToEnglish() {
        Issue issue = inspect(url -> new SiteInspector.Fetched(404, ""), sitemapGroup, sitemapSite)
                .get(0);
        IssueMessages messages = new SiteInspector().messages();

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
                sitemapGroup,
                unset);

        assertEquals(Map.of("problem", "noUrl"), issues.get(0).data());
    }

    @Test
    void readsOnlyAnHttpOrHttpsRootUrl() {
        assertEquals("http://example.org/sitemap.xml", SiteInspector.sitemapUrl(" http://example.org "));
        assertEquals(
                "https://example.org/sites/digitall/sitemap.xml",
                SiteInspector.sitemapUrl("https://example.org/sites/digitall"));
        assertNull(SiteInspector.sitemapUrl(""));
        assertNull(SiteInspector.sitemapUrl("example.org"));
        assertNull(SiteInspector.sitemapUrl("file:///etc/passwd"));
        assertNull(SiteInspector.sitemapUrl("https://exa mple.org"));
    }

    @Test
    void targetsTheSiteNode() {
        Issue issue = inspect(url -> new SiteInspector.Fetched(500, ""), sitemapGroup, sitemapSite)
                .get(0);

        assertEquals("site", issue.target().nodeUuid());
        assertNull(issue.target().property());
    }

    private final List<String> requested = new ArrayList<>();
    private final CheckGroup aiGroup = group(
            "geo",
            new SiteInspector(),
            Map.of(
                    SiteInspector.ROBOTS_PRESENT,
                    new Fixed(MINOR),
                    SiteInspector.NAMED_IN_ROBOTS,
                    new Fixed(MINOR),
                    SiteInspector.LLMS_PRESENT,
                    new Fixed(MINOR)),
            Map.of());

    private static Subject site(String root) {
        return subject(
                "site", Set.of("jnt:virtualsite"), root == null ? Map.of() : Map.of("sitemapIndexURL", List.of(root)));
    }

    private List<String> found(String robots, Subject site) {
        SiteInspector inspector = new SiteInspector(url -> {
            requested.add(url);
            if (url.endsWith("/robots.txt")) {
                return robots == null ? new SiteInspector.Fetched(404, "") : new SiteInspector.Fetched(200, robots);
            }
            return new SiteInspector.Fetched(404, "");
        });
        return inspector.inspect(List.of(aiGroup), List.of(site)).stream()
                .map(i -> i.checkId() + ":" + i.data().getOrDefault("problem", ""))
                .toList();
    }

    @Test
    void asksTheFilesAtTheRootOfTheHostOfTheSite() {
        assertEquals(
                List.of("namedInRobots:", "llmsPresent:status"),
                found("User-agent: *\nDisallow: /cms/", site("https://www.acme.com/sites/acme/")));
        assertEquals(List.of("https://www.acme.com/robots.txt", "https://www.acme.com/llms.txt"), requested);
    }

    @Test
    void passesARobotsFileThatNamesAnAiCrawler() {
        assertEquals(
                List.of("llmsPresent:status"),
                found("User-agent: GPTBot\nDisallow: /\n", site("http://localhost:8080")));
        assertTrue(SiteInspector.namesAiCrawler("user-agent:ClaudeBot"));
        assertFalse(SiteInspector.namesAiCrawler("# GPTBot is welcome\nUser-agent: *"));
    }

    @Test
    void reportsAMissingRobotsFileAndASiteWithNoRootUrl() {
        assertEquals(List.of("robotsPresent:status", "llmsPresent:status"), found(null, site("https://acme.com")));
        assertEquals(List.of("robotsPresent:noUrl", "llmsPresent:noUrl"), found(null, site(null)));
    }

    @Test
    void aGroupWithAllItsChecksReportsASiteWithNoRootUrlOnceForEachFileWithoutAskingAnything() {
        CheckGroup all = group(
                "site",
                new SiteInspector(),
                Map.of(
                        SiteInspector.INVALID_SITEMAP,
                        new Fixed(MAJOR),
                        SiteInspector.ROBOTS_PRESENT,
                        new Fixed(MAJOR),
                        SiteInspector.NAMED_IN_ROBOTS,
                        new Fixed(MAJOR),
                        SiteInspector.LLMS_PRESENT,
                        new Fixed(MINOR)),
                Map.of());

        List<String> checks = inspect(
                        url -> {
                            throw new AssertionError(url);
                        },
                        all,
                        site(null))
                .stream()
                .map(issue -> issue.checkId() + ":" + issue.data().get("problem"))
                .toList();

        assertEquals(List.of("invalidSitemap:noUrl", "robotsPresent:noUrl", "llmsPresent:noUrl"), checks);
    }
}
