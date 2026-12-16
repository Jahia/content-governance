package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Direction.MAX;
import static org.jahia.community.contentgovernance.api.Direction.MIN;
import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.api.Severity.MINOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.jahia.community.contentgovernance.api.Check;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.RenderedPage;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.junit.jupiter.api.Test;

class SeoInspectorTest {

    private static final String COMPLETE_HEAD = """
        <title>A page title of more than thirty characters</title>
        <meta name="description" content="A meta description long enough for the check of the group.">
        <meta property="og:title" content="Title">
        <meta property="og:description" content="Description">
        <meta property="og:type" content="website">
        <meta property="og:image" content="https://example.com/a.png">
        <meta property="og:url" content="https://example.com/page.html">
        <link rel="canonical" href="https://example.com/page.html">
        <script type="application/ld+json">{"@type": "WebPage", "dateModified": "2026-12-01"}</script>
        """;

    private final SeoInspector inspector = new SeoInspector();

    private record Page(String nodeUuid, RenderedPage renderedPage) implements Subject {
        @Override
        public String language() {
            return "en";
        }

        @Override
        public boolean isNodeType(String type) {
            return "jnt:page".equals(type);
        }

        @Override
        public List<String> values(String name) {
            return List.of();
        }
    }

    private static CheckGroup all() {
        Map<String, Check> checks = new HashMap<>();
        for (String id : List.of(
                SeoInspector.INDEXABLE,
                SeoInspector.FOLLOW_LINKS,
                SeoInspector.OPEN_GRAPH,
                SeoInspector.CANONICAL,
                SeoInspector.STRUCTURED_DATA,
                SeoInspector.STRUCTURED_DATA_VALID,
                SeoInspector.DATE_MODIFIED)) {
            checks.put(id, new Fixed(MAJOR));
        }
        checks.put(SeoInspector.TITLE_TOO_SHORT, new Graded(MIN, 30L, 10L));
        checks.put(SeoInspector.TITLE_TOO_LONG, new Graded(MAX, null, 60L));
        checks.put(SeoInspector.DESCRIPTION_TOO_SHORT, new Graded(MIN, null, 50L));
        checks.put(SeoInspector.DESCRIPTION_TOO_LONG, new Graded(MAX, 160L, null));
        return group("seo", new SeoInspector(), checks, Map.of());
    }

    private List<Issue> inspect(CheckGroup group, String head) {
        String html = "<!DOCTYPE html><html><head>" + head + "</head><body><p>Text</p></body></html>";
        return inspector.inspect(List.of(group), List.of(new Page("page", RenderedPage.rendered(html))));
    }

    private List<Issue> inspect(String head) {
        return inspect(all(), head);
    }

    private List<String> found(String head) {
        return inspect(head).stream().map(SeoInspectorTest::describe).toList();
    }

    private static String describe(Issue issue) {
        return issue.data().isEmpty() ? issue.checkId() : issue.checkId() + " " + new TreeMap<>(issue.data());
    }

    private static String without(String line) {
        return COMPLETE_HEAD.replace(line, "");
    }

    @Test
    void aCompletePageHasNoIssue() {
        assertEquals(List.of(), found(COMPLETE_HEAD));
    }

    @Test
    void everyIssuePointsAtTheMainResource() {
        List<Issue> issues = inspect("");
        assertTrue(issues.size() > 5);
        assertTrue(issues.stream().allMatch(issue -> issue.target().equals(Target.node("page"))));
    }

    @Test
    void aMissingOrEmptyTitleHasZeroCharacters() {
        String withoutTitle = without("<title>A page title of more than thirty characters</title>");
        assertEquals(List.of("titleTooShort {value=0}"), found(withoutTitle));
        assertEquals(List.of("titleTooShort {value=0}"), found(withoutTitle + "<title>  </title>"));
    }

    @Test
    void theTitleIsMeasuredOnItsTextWithCollapsedSpaces() {
        String withoutTitle = without("<title>A page title of more than thirty characters</title>");
        assertEquals(
                List.of("titleTooShort {value=11}"), found(withoutTitle + "<title>\n  Short   one &amp; </title>"));
        assertEquals(List.of("titleTooLong {value=61}"), found(withoutTitle + "<title>" + "x".repeat(61) + "</title>"));
    }

    @Test
    void theDescriptionIsMeasuredOnTheContentOfItsMetaTag() {
        String withoutDescription = without(
                "<meta name=\"description\" content=\"A meta description long enough for the check of the group.\">");
        assertEquals(List.of("descriptionTooShort {value=0}"), found(withoutDescription));
        assertEquals(
                List.of("descriptionTooShort {value=0}"),
                found(withoutDescription + "<meta name=\"description\" content=\"   \">"));
        assertEquals(
                List.of("descriptionTooShort {value=5}"),
                found(withoutDescription + "<meta name=\"Description\" content=\" Short \">"));
        assertEquals(
                List.of("descriptionTooLong {value=161}"),
                found(withoutDescription + "<meta name=\"description\" content=\"" + "x".repeat(161) + "\">"));
    }

    @Test
    void aMessagePrintsTheThresholdThatTheIssuePasses() {
        CheckGroup group = all();
        String withoutTitle = without("<title>A page title of more than thirty characters</title>");
        Issue major = inspect(group, withoutTitle + "<title>Short</title>").get(0);
        Issue minor = inspect(group, withoutTitle + "<title>Twenty characters...</title>")
                .get(0);

        assertEquals(MAJOR, group.severity(SeoInspector.TITLE_TOO_SHORT, major.data()));
        assertEquals("The title has 5 characters, fewer than 10.", group.message(major, Locale.ENGLISH));
        assertEquals("Le titre compte 5 caractères, moins de 10.", group.message(major, Locale.FRENCH));
        assertEquals(MINOR, group.severity(SeoInspector.TITLE_TOO_SHORT, minor.data()));
        assertEquals("The title has 20 characters, fewer than 30.", group.message(minor, Locale.ENGLISH));
    }

    @Test
    void theRobotsTagReportsNoindexAndNofollow() {
        assertEquals(
                List.of("indexable {robots=noindex, follow}"),
                found(COMPLETE_HEAD + "<meta name=\"robots\" content=\"noindex, follow\">"));
        assertEquals(
                List.of("indexable {robots=none}", "followLinks {robots=none}"),
                found(COMPLETE_HEAD + "<meta name=\"ROBOTS\" content=\"NONE\">"));
        assertEquals(
                List.of("followLinks {robots=index,nofollow}"),
                found(COMPLETE_HEAD + "<meta name=\"robots\" content=\"index,nofollow\">"));
        assertEquals(List.of(), found(COMPLETE_HEAD + "<meta name=\"robots\">"));
        assertEquals(List.of(), found(COMPLETE_HEAD + "<meta name=\"robots\" content=\"noindexing\">"));
    }

    @Test
    void eachOpenGraphTagMustHoldAValueAndOgUrlAnAbsoluteUrl() {
        assertEquals(
                List.of("openGraph {problem=missing, tag=og:image}"),
                found(without("<meta property=\"og:image\" content=\"https://example.com/a.png\">")));
        assertEquals(
                List.of("openGraph {problem=missing, tag=og:type}"),
                found(COMPLETE_HEAD.replace("content=\"website\"", "content=\"  \"")));
        assertEquals(
                List.of("openGraph {problem=relativeUrl, tag=og:url, value=/page.html}"),
                found(COMPLETE_HEAD.replace(
                        "content=\"https://example.com/page.html\">\n<link", "content=\" /page.html \">\n<link")));
        assertEquals(List.of(), found(COMPLETE_HEAD.replace("property=\"og:title\"", "property=\"OG:Title\"")));
    }

    @Test
    void theCanonicalLinkNeedsAnHref() {
        String withoutCanonical = without("<link rel=\"canonical\" href=\"https://example.com/page.html\">");
        assertEquals(List.of("canonical"), found(withoutCanonical));
        assertEquals(List.of("canonical"), found(withoutCanonical + "<link rel=\"canonical\" href=\" \">"));
        assertEquals(List.of(), found(withoutCanonical + "<link rel=\"Alternate  CANONICAL\" href=\"/p.html\">"));
    }

    @Test
    void aPageWithoutJsonLdHasNoStructuredData() {
        String withoutJsonLd = without("<script type=\"application/ld+json\">{\"@type\": \"WebPage\", \"dateModified\":"
                + " \"2026-12-01\"}</script>");
        String dated = "<meta property=\"article:modified_time\" content=\"2026-12-01\">";
        assertEquals(List.of("structuredData"), found(withoutJsonLd + dated));
        assertEquals(
                List.of("structuredData"),
                found(withoutJsonLd + dated + "<script type=\"application/json\">{\"@type\": \"WebPage\"}</script>"));
        assertEquals(
                List.of(),
                found(withoutJsonLd + dated
                        + "<script type=\"Application/LD+JSON\">{\"@type\": \"WebPage\"}</script>"));
    }

    @Test
    void aJsonLdBlockThatDoesNotParseIsInvalid() {
        for (String text : List.of("{\"@type\": ", "", "  ", "{} {}", "{'@type': 'Event'}")) {
            List<Issue> issues = inspect(COMPLETE_HEAD + "<script type=\"application/ld+json\">" + text + "</script>");
            assertEquals(1, issues.size(), text);
            assertEquals(SeoInspector.STRUCTURED_DATA_VALID, issues.get(0).checkId());
            assertEquals("notParsed", issues.get(0).data().get("problem"));
            assertTrue(!issues.get(0).data().get("message").isBlank(), text);
        }
    }

    @Test
    void aJsonLdNodeMustHoldOnePropertyOfEachRequiredGroupOfItsType() {
        assertEquals(
                List.of("structuredDataValid {problem=missingProperties, properties=location, type=Event}"),
                found(COMPLETE_HEAD
                        + "<script type=\"application/ld+json\">"
                        + "{\"@type\": \"Event\", \"name\": \"Launch\", \"startDate\": \"2026-12-10\"}</script>"));
        assertEquals(
                List.of("structuredDataValid {problem=missingProperties, properties=offers | review | aggregateRating,"
                        + " type=Product}"),
                found(COMPLETE_HEAD
                        + "<script type=\"application/ld+json\">"
                        + "{\"@graph\": [{\"@type\": \"https://schema.org/Product\", \"name\": \"A\"}]}</script>"));
        assertEquals(
                List.of("structuredDataValid {problem=missingProperties, properties=image, type=Recipe}"),
                found(COMPLETE_HEAD
                        + "<script type=\"application/ld+json\">"
                        + "[{\"@type\": [\"Article\", \"Recipe\"], \"name\": \"Soup\", \"image\": \"\"}]</script>"));
        assertEquals(
                List.of(),
                found(COMPLETE_HEAD
                        + "<script type=\"application/ld+json\">"
                        + "{\"@type\": \"schema:Product\", \"name\": \"A\", \"offers\": null}</script>"));
    }

    @Test
    void theModificationDateComesFromATagOrFromJsonLd() {
        String withoutJsonLd = without("<script type=\"application/ld+json\">{\"@type\": \"WebPage\", \"dateModified\":"
                + " \"2026-12-01\"}</script>");
        String other = "<script type=\"application/ld+json\">{\"@type\": \"WebPage\"}</script>";
        assertEquals(List.of("dateModified"), found(withoutJsonLd + other));
        for (String tag : List.of(
                "<meta property=\"article:modified_time\" content=\"2026-12-01\">",
                "<meta property=\"og:updated_time\" content=\"2026-12-01\">",
                "<meta name=\"Last-Modified\" content=\"2026-12-01\">",
                "<meta name=\"DCTERMS.modified\" content=\"2026-12-01\">",
                "<meta itemprop=\"dateModified\" content=\"2026-12-01\">",
                "<script type=\"application/ld+json\">[{\"page\": {\"mainEntity\": {\"dateModified\":"
                        + " \"x\"}}}]</script>")) {
            assertEquals(List.of(), found(withoutJsonLd + other + tag), tag);
        }
        assertEquals(
                List.of("dateModified"),
                found(withoutJsonLd + other + "<meta property=\"Article:Modified_Time\" content=\"2026-12-01\">"));
        assertEquals(
                List.of(SeoInspector.STRUCTURED_DATA_VALID, SeoInspector.DATE_MODIFIED),
                inspect(withoutJsonLd + other
                                + "<script type=\"application/ld+json\">{\"dateModified\": \"2026-12-01\"</script>")
                        .stream()
                        .map(Issue::checkId)
                        .toList());
    }

    @Test
    void aDisabledCheckReportsNothing() {
        CheckGroup none = group("none", inspector, Map.of(), Map.of());
        assertEquals(List.of(), inspect(none, ""));
    }

    @Test
    void aPageThatDidNotRenderFailsTheGroup() {
        assertThrows(
                IllegalStateException.class,
                () -> inspector.inspect(
                        List.of(all()), List.of(new Page("page", RenderedPage.failed("The page redirects")))));
    }
}
