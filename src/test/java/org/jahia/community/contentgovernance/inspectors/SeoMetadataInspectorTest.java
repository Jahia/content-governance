package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Direction.MAX;
import static org.jahia.community.contentgovernance.api.Direction.MIN;
import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.api.Severity.MINOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

class SeoMetadataInspectorTest {

    private final SeoMetadataInspector inspector = new SeoMetadataInspector(Fixtures.fields(List.of(), List.of()));
    private final CheckGroup group = group(
            "seo",
            inspector,
            Map.of(
                    SeoMetadataInspector.TITLE_TOO_SHORT,
                    new Graded(MIN, null, 30L),
                    SeoMetadataInspector.TITLE_TOO_LONG,
                    new Graded(MAX, 60L, null),
                    SeoMetadataInspector.DESCRIPTION_TOO_SHORT,
                    new Graded(MIN, null, 10L),
                    SeoMetadataInspector.DESCRIPTION_TOO_LONG,
                    new Graded(MAX, 20L, null)),
            Map.of());

    private static Subject page(String id, String title, String description) {
        Map<String, List<String>> properties = new HashMap<>();
        if (title != null) {
            properties.put("jcr:title", List.of(title));
        }
        if (description != null) {
            properties.put("jcr:description", List.of(description));
        }
        return subject(id, Set.of("jnt:page", "mix:title"), properties);
    }

    private List<String> found(Subject... pages) {
        return inspector.inspect(List.of(group), List.of(pages)).stream()
                .map(i -> i.target().nodeUuid() + ":" + i.checkId())
                .toList();
    }

    @Test
    void checksTheTitleAndTheDescriptionWithTheThresholdsOfTheGroup() {
        String title = "A title of forty characters, or close to";
        assertEquals(
                List.of(
                        "short:descriptionTooShort",
                        "long:titleTooLong",
                        "long:descriptionTooLong",
                        "missing:titleTooShort",
                        "missing:descriptionTooShort"),
                found(
                        page("short", title, "Too short"),
                        page("long", title.repeat(2), "Much longer than twenty characters"),
                        page("missing", null, null),
                        page("fine", title, "Fifteen chars..")));
    }

    @Test
    void targetsThePropertyAndGivesTheLength() {
        Issue issue = inspector
                .inspect(List.of(group), List.of(page("p", "Short", "Fifteen chars..")))
                .get(0);
        assertEquals("jcr:title", issue.target().property());
        assertEquals(Map.of("value", "5"), issue.data());
    }

    @Test
    void aMessagePrintsTheThresholdThatTheIssuePassesWhenItIsRead() {
        CheckGroup levels = group(
                "levels", inspector, Map.of(SeoMetadataInspector.TITLE_TOO_SHORT, new Graded(MIN, 30L, 10L)), Map.of());
        List<Issue> issues = inspector.inspect(
                List.of(levels), List.of(page("major", "Short", null), page("minor", "Twenty characters...", null)));

        assertEquals(
                MAJOR,
                levels.severity(
                        SeoMetadataInspector.TITLE_TOO_SHORT, issues.get(0).data()));
        assertEquals("The title has 5 characters, fewer than 10.", levels.message(issues.get(0), Locale.ENGLISH));
        assertEquals("Le titre compte 5 caractères, moins de 10.", levels.message(issues.get(0), Locale.FRENCH));
        assertEquals(
                MINOR,
                levels.severity(
                        SeoMetadataInspector.TITLE_TOO_SHORT, issues.get(1).data()));
        assertEquals("The title has 20 characters, fewer than 30.", levels.message(issues.get(1), Locale.ENGLISH));
    }

    @Test
    void readsTheTitleFromThePrimaryItemOfATypeWithoutJcrTitle() {
        Subject post = subject("post", Set.of("jmix:mainResource", "jmix:description"), Map.of("title", List.of("A")));
        List<Issue> issues = inspector.inspect(List.of(group), List.of(post));
        assertEquals(
                List.of("titleTooShort", "descriptionTooShort"),
                issues.stream().map(Issue::checkId).toList());
        assertEquals("title", issues.get(0).target().property());
    }

    @Test
    void skipsTheTitleOfATypeWithNoTitle() {
        Subject listing = subject("listing", Set.of("jmix:mainResource"), Map.of());
        assertTrue(inspector.inspect(List.of(group), List.of(listing)).isEmpty());
    }

    @Test
    void skipsContentThatIsNoMainResource() {
        Subject text = subject("text", Set.of("jnt:text"), Map.of());
        assertTrue(inspector.inspect(List.of(group), List.of(text)).isEmpty());
    }
}
