package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Direction.MAX;
import static org.jahia.community.contentgovernance.api.Severity.MINOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.foreignIssue;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jahia.community.contentgovernance.api.Check;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.junit.jupiter.api.Test;

class ForeignInspectorsTest {

    private static CheckGroup all(ForeignInspector inspector, Map<String, List<String>> settings) {
        Map<String, Check> checks = new HashMap<>();
        inspector.checkIds().forEach(id -> checks.put(id, new Fixed(MINOR)));
        return group("r", inspector, checks, settings);
    }

    private static void accepts(
            ForeignInspector inspector,
            CheckGroup group,
            String check,
            Map<String, String> locator,
            Map<String, String> data) {
        assertDoesNotThrow(() -> inspector.validate(group, foreignIssue("r", check, locator, data)));
    }

    private static void rejects(
            ForeignInspector inspector,
            CheckGroup group,
            String check,
            Map<String, String> locator,
            Map<String, String> data) {
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(group, foreignIssue("r", check, locator, data)));
    }

    @Test
    void anElementMayAlsoPointIntoTheEditFrame() {
        EcodesignInspector inspector = new EcodesignInspector();
        CheckGroup group = all(inspector, Map.of());
        Map<String, String> image = Map.of("url", "/a.jpg", "format", "JPEG");
        accepts(
                inspector,
                group,
                "imageFormats",
                Map.of("selector", "main > img", "editFrameSelector", "body > div > div:nth-of-type(2) > img"),
                image);
        rejects(inspector, group, "imageFormats", Map.of("editFrameSelector", "body > div > img"), image);
        rejects(
                inspector,
                group,
                "imageFormats",
                Map.of("selector", "img", "editFrameSelector", "h".repeat(ForeignShape.MAX_LENGTH + 1)),
                image);
        rejects(inspector, group, "imageFormats", Map.of("selector", "img", "nodePath", "/sites/a"), image);
        SeoTagsInspector seoTags = new SeoTagsInspector();
        rejects(seoTags, all(seoTags, Map.of()), "canonical", Map.of("editFrameSelector", "head"), Map.of());
    }

    @Test
    void seoTagIssuesNameTheirProblem() {
        SeoTagsInspector inspector = new SeoTagsInspector();
        CheckGroup group = all(inspector, Map.of());
        accepts(inspector, group, "openGraph", Map.of(), Map.of("problem", "missing", "tag", "og:image"));
        accepts(inspector, group, "canonical", Map.of(), Map.of());
        accepts(
                inspector,
                group,
                "structuredDataValid",
                Map.of("selector", "script:nth-of-type(2)"),
                Map.of("problem", "missingProperties", "type", "Event", "properties", "startDate"));
        rejects(inspector, group, "openGraph", Map.of(), Map.of("tag", "og:image"));
        rejects(inspector, group, "openGraph", Map.of(), Map.of("problem", "tooLong", "tag", "og:image"));
        rejects(inspector, group, "canonical", Map.of("selector", "head"), Map.of());
    }

    @Test
    void anEcodesignMeasurePassesTheStricterThresholdOfItsGroup() {
        EcodesignInspector inspector = new EcodesignInspector();
        Map<String, Check> checks = new HashMap<>();
        inspector.checkIds().forEach(id -> checks.put(id, new Fixed(MINOR)));
        checks.put("pageWeight", new Graded(MAX, 1500L, 5000L));
        checks.put("requests", new Graded(MAX, null, 10L));
        checks.put("domSize", new Graded(MAX, 2500L, 1500L));
        checks.put("heavyAssets", new Graded(MAX, 300L, null));
        CheckGroup group = group("r", inspector, checks, Map.of());
        accepts(inspector, group, "pageWeight", Map.of(), Map.of("value", "1501"));
        rejects(inspector, group, "pageWeight", Map.of(), Map.of("value", "1500"));
        rejects(inspector, group, "pageWeight", Map.of(), Map.of("value", "2000", "max", "1500"));
        accepts(inspector, group, "requests", Map.of(), Map.of("value", "11"));
        rejects(inspector, group, "requests", Map.of(), Map.of("value", "10"));
        rejects(inspector, group, "requests", Map.of(), Map.of("value", "eleven"));
        accepts(inspector, group, "domSize", Map.of(), Map.of("value", "1501"));
        rejects(inspector, group, "domSize", Map.of(), Map.of("value", "1500"));
        accepts(inspector, group, "heavyAssets", Map.of(), Map.of("url", "/app.js", "value", "400"));
        accepts(inspector, group, "imageFormats", Map.of("selector", "img"), Map.of("url", "/a.jpg", "format", "JPEG"));
        rejects(inspector, group, "imageFormats", Map.of(), Map.of("url", "/a.jpg", "format", "JPEG"));
    }

    @Test
    void geoPageIssuesCarryNoData() {
        GeoPageInspector inspector = new GeoPageInspector();
        CheckGroup group = all(inspector, Map.of());
        accepts(inspector, group, "dateModified", Map.of(), Map.of());
        rejects(inspector, group, "dateModified", Map.of(), Map.of("words", "12"));
        rejects(inspector, group, "contentInInitialHtml", Map.of(), Map.of());
    }

    @Test
    void aMeasureOfACheckWithNoThresholdOrWithNoValueIsRefused() {
        EcodesignInspector inspector = new EcodesignInspector();
        CheckGroup group = group("r", inspector, Map.of("pageWeight", new Graded(MAX, 1000L, null)), Map.of());
        rejects(inspector, group, "requests", Map.of(), Map.of("value", "11"));
        rejects(inspector, all(inspector, Map.of()), "requests", Map.of(), Map.of("value", "11"));
        rejects(inspector, group, "pageWeight", Map.of(), Map.of());
    }
}
