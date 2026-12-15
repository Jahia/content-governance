package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.api.Severity.MINOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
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
                    new Fixed(MAJOR),
                    SeoMetadataInspector.TITLE_TOO_LONG,
                    new Fixed(MINOR),
                    SeoMetadataInspector.DESCRIPTION_TOO_SHORT,
                    new Fixed(MAJOR),
                    SeoMetadataInspector.DESCRIPTION_TOO_LONG,
                    new Fixed(MINOR)),
            Map.of(
                    "minTitle",
                    List.of("30"),
                    "maxTitle",
                    List.of("60"),
                    "minDescription",
                    List.of("10"),
                    "maxDescription",
                    List.of("20")));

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
    void checksTheTitleAndTheDescriptionWithTheSettingsOrTheirDefaults() {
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
    void targetsThePropertyAndGivesTheLimit() {
        Issue issue = inspector
                .inspect(List.of(group), List.of(page("p", "Short", "Fifteen chars..")))
                .get(0);
        assertEquals("jcr:title", issue.target().property());
        assertEquals(Map.of("length", "5", "min", "30"), issue.data());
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
