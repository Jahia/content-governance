package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.api.Severity.MINOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.fields;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.rule;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

class RichTextInspectorTest {

    private final RichTextInspector inspector = new RichTextInspector(fields(List.of("text"), List.of()));

    private static Rule allChecks() {
        Map<String, Check> checks = new HashMap<>();
        RichTextInspector.CHECKS.forEach(check -> checks.put(check, new Fixed(MINOR)));
        return rule("rich", new RichTextInspector(), checks, Map.of());
    }

    private static Subject text(String id, String html) {
        return subject(id, Set.of("jnt:bigText"), Map.of("text", List.of(html)));
    }

    private List<String> found(Subject... subjects) {
        return inspector.inspect(List.of(allChecks()), List.of(subjects)).stream()
                .map(i -> i.target().nodeUuid() + ":" + i.checkId())
                .toList();
    }

    @Test
    void findsEachProblemInTheHtmlOfARichText() {
        assertEquals(
                List.of(
                        "a:imageAltMissing",
                        "a:imageAltMissing",
                        "a:linkNameMissing",
                        "a:linkTextVague",
                        "a:frameTitleMissing",
                        "a:tableHeaderMissing",
                        "a:headingEmpty",
                        "a:headingLevelSkipped"),
                found(text("a", """
                    <h2>Title</h2><p><img src="x.png"> <a href="/x"><img src="y.png"></a></p>
                    <iframe src="https://video"></iframe>
                    <table><tr><td>a</td><td>b</td></tr><tr><td>1</td><td>2</td></tr></table>
                    <h4> </h4><p><a href="/more">Read more &raquo;</a></p>\
                    """)));
    }

    @Test
    void passesCleanHtml() {
        assertTrue(found(text("a", """
            <h2>Prices</h2><h3>Plans</h3><p><img src="x.png" alt=""><a href="/x"><img src="y.png" alt="Home"></a>
            <a href="/pricing">Read the pricing guide</a></p><iframe src="v" title="Video of the launch"></iframe>
            <table><tr><th>Plan</th><th>Price</th></tr><tr><td>1</td><td>2</td></tr></table>
            <table role="presentation"><tr><td>a</td><td>b</td></tr><tr><td>1</td><td>2</td></tr></table>\
            """)).isEmpty());
    }

    @Test
    void findsAnIdThatRepeatsAcrossTheRichTextsOfThePage() {
        assertEquals(
                List.of("b:duplicateId"),
                found(text("a", "<p id=\"intro\">One</p>"), text("b", "<p id=\"intro\">Two</p><p id=\"x\">3</p>")));
    }

    @Test
    void targetsThePropertyAndKeepsTheElementInTheData() {
        Issue issue = inspector
                .inspect(List.of(allChecks()), List.of(text("a", "<img src=\"x.png\">")))
                .get(0);
        assertEquals("text", issue.target().property());
        assertEquals("en", issue.target().language());
        assertEquals(Map.of("html", "<img src=\"x.png\">"), issue.data());
    }

    @Test
    void runsOnlyTheEnabledChecks() {
        Rule onlyImages = rule(
                "images",
                new RichTextInspector(),
                Map.of(RichTextInspector.IMAGE_ALT_MISSING, new Fixed(MAJOR)),
                Map.of());
        List<Issue> issues =
                inspector.inspect(List.of(onlyImages), List.of(text("a", "<img src=\"x.png\"><a href=\"/x\"></a>")));
        assertEquals(
                List.of(RichTextInspector.IMAGE_ALT_MISSING),
                issues.stream().map(Issue::checkId).toList());
    }
}
