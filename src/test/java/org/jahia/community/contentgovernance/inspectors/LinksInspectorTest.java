package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.api.Severity.MINOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.fields;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

class LinksInspectorTest {

    private final List<Set<String>> requested = new ArrayList<>();
    private final LinksInspector.Resolver resolver = new LinksInspector.Resolver() {
        @Override
        public Set<String> siteHosts(String nodeUuid) {
            return Set.of("www.acme.com");
        }

        @Override
        public LinksInspector.Reach internal(String pathOrUuid) {
            return switch (pathOrUuid) {
                case "/sites/acme/home/gone", "00000000-0000-0000-0000-000000000000" -> LinksInspector.Reach.MISSING;
                case "/sites/acme/home/draft" -> LinksInspector.Reach.NOT_PUBLISHED;
                default -> LinksInspector.Reach.FOUND;
            };
        }

        @Override
        public Map<String, Integer> external(Set<String> urls) {
            requested.add(urls);
            Map<String, Integer> statuses = new HashMap<>();
            urls.forEach(url -> statuses.put(url, url.contains("missing") ? 404 : url.contains("down") ? 0 : 200));
            return statuses;
        }
    };
    private final LinksInspector inspector = new LinksInspector(fields(List.of("text"), List.of()), resolver);

    private static CheckGroup group(Map<String, List<String>> settings) {
        Map<String, List<String>> all = new HashMap<>(Map.of(LinksInspector.CHECK_EXTERNAL, List.of("true")));
        all.putAll(settings);
        return Fixtures.group(
                "links",
                new LinksInspector(),
                Map.of(
                        LinksInspector.BROKEN,
                        new Fixed(MAJOR),
                        LinksInspector.HARDCODED_URLS,
                        new Fixed(MINOR),
                        LinksInspector.MIXED_CONTENT,
                        new Fixed(MINOR)),
                all);
    }

    private static Subject text(String html) {
        return subject("text", Set.of("jnt:bigText"), Map.of("text", List.of(html)));
    }

    private List<String> found(CheckGroup group, Subject... subjects) {
        return inspector.inspect(List.of(group), List.of(subjects)).stream()
                .map(i -> i.checkId() + ":" + i.data().getOrDefault("problem", "") + ":"
                        + i.data().get("url"))
                .toList();
    }

    @Test
    void findsBrokenHardcodedAndInsecureLinks() {
        assertEquals(
                List.of(
                        "broken:missing:/cms/{mode}/{lang}/sites/acme/home/gone.html",
                        "broken:notPublished:/cms/{mode}/{lang}/sites/acme/home/draft.html#top",
                        "hardcodedUrls::https://www.acme.com/about",
                        "broken:status:https://example.org/missing",
                        "broken:unreachable:https://down.example.org/",
                        "mixedContent::http://cdn.example.org/a.png"),
                found(group(Map.of()), text("""
                    <a href="/cms/{mode}/{lang}/sites/acme/home/gone.html">Gone</a>
                    <a href="/cms/{mode}/{lang}/sites/acme/home/draft.html#top">Draft</a>
                    <a href="/cms/{mode}/{lang}/sites/acme/home/fine.html">Fine</a>
                    <a href="https://www.acme.com/about">About</a>
                    <a href="https://example.org/missing">Missing</a>
                    <a href="https://down.example.org/">Down</a>
                    <a href="https://example.org/fine">Fine</a>
                    <a href="mailto:a@acme.com">Mail</a><a href="#top">Top</a>
                    <img src="http://cdn.example.org/a.png" alt="">\
                    """)));
    }

    @Test
    void checksTheLinkPropertiesOfALinkComponent() {
        Subject link = subject(
                "link",
                Set.of("jnt:linkList"),
                Map.of(
                        "j:linknode",
                        List.of("00000000-0000-0000-0000-000000000000"),
                        "j:url",
                        List.of("http://www.acme.com/x")));
        List<Issue> issues = inspector.inspect(List.of(group(Map.of())), List.of(link));
        assertEquals(
                List.of("mixedContent:j:url", "hardcodedUrls:j:url", "broken:j:linknode"),
                issues.stream()
                        .map(i -> i.checkId() + ":" + i.target().property())
                        .toList());
    }

    @Test
    void requestsNoExternalLinkWhenTheGroupSaysSo() {
        assertTrue(found(
                        group(Map.of("checkExternalLinks", List.of("false"))),
                        text("<a href=\"https://example.org/missing\">x</a>"))
                .isEmpty());
        assertTrue(requested.isEmpty());
    }

    @Test
    void readsTheJcrPathOfALinkOfJahia() {
        assertEquals("/sites/acme/home/about", LinksInspector.jcrPath("/cms/{mode}/{lang}/sites/acme/home/about.html"));
        assertEquals(
                "/sites/acme/files/a b.pdf", LinksInspector.jcrPath("/files/{workspace}/sites/acme/files/a%20b.pdf"));
        assertEquals(null, LinksInspector.jcrPath("/about-us"));
    }
}
