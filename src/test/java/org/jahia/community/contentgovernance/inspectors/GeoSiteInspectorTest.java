package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MINOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.rule;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

class GeoSiteInspectorTest {

    private final List<String> requested = new ArrayList<>();
    private final Rule rule = rule(
            "geo",
            new GeoSiteInspector(),
            Map.of(
                    GeoSiteInspector.ROBOTS_PRESENT,
                    new Fixed(MINOR),
                    GeoSiteInspector.NAMED_IN_ROBOTS,
                    new Fixed(MINOR),
                    GeoSiteInspector.LLMS_PRESENT,
                    new Fixed(MINOR)),
            Map.of());

    private static Subject site(String root) {
        return subject(
                "site", Set.of("jnt:virtualsite"), root == null ? Map.of() : Map.of("sitemapIndexURL", List.of(root)));
    }

    private List<String> found(String robots, Subject site) {
        GeoSiteInspector inspector = new GeoSiteInspector(url -> {
            requested.add(url);
            if (url.endsWith("/robots.txt")) {
                return robots == null
                        ? new SitemapInspector.Fetched(404, "")
                        : new SitemapInspector.Fetched(200, robots);
            }
            return new SitemapInspector.Fetched(404, "");
        });
        return inspector.inspect(List.of(rule), List.of(site)).stream()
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
        assertTrue(GeoSiteInspector.namesAiCrawler("user-agent:ClaudeBot"));
        assertFalse(GeoSiteInspector.namesAiCrawler("# GPTBot is welcome\nUser-agent: *"));
    }

    @Test
    void reportsAMissingRobotsFileAndASiteWithNoRootUrl() {
        assertEquals(List.of("robotsPresent:status", "llmsPresent:status"), found(null, site("https://acme.com")));
        assertEquals(List.of("robotsPresent:noUrl", "llmsPresent:noUrl"), found(null, site(null)));
    }
}
