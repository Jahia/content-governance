package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MINOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.foreignIssue;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.rule;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jahia.community.contentgovernance.api.Check;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Rule;
import org.junit.jupiter.api.Test;

class ForeignInspectorsTest {

    private static Rule all(ForeignInspector inspector, Map<String, List<String>> settings) {
        Map<String, Check> checks = new HashMap<>();
        inspector.checkIds().forEach(id -> checks.put(id, new Fixed(MINOR)));
        return rule("r", inspector, checks, settings);
    }

    private static void accepts(
            ForeignInspector inspector,
            Rule rule,
            String check,
            Map<String, String> locator,
            Map<String, String> data) {
        assertDoesNotThrow(() -> inspector.validate(rule, foreignIssue("r", check, locator, data)));
    }

    private static void rejects(
            ForeignInspector inspector,
            Rule rule,
            String check,
            Map<String, String> locator,
            Map<String, String> data) {
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(rule, foreignIssue("r", check, locator, data)));
    }

    @Test
    void anElementMayAlsoPointIntoTheEditFrame() {
        EcodesignInspector inspector = new EcodesignInspector();
        Rule rule = all(inspector, Map.of());
        Map<String, String> image = Map.of("url", "/a.jpg", "format", "JPEG");
        accepts(
                inspector,
                rule,
                "imageFormats",
                Map.of("selector", "main > img", "editFrameSelector", "body > div > div:nth-of-type(2) > img"),
                image);
        rejects(inspector, rule, "imageFormats", Map.of("editFrameSelector", "body > div > img"), image);
        rejects(
                inspector,
                rule,
                "imageFormats",
                Map.of("selector", "img", "editFrameSelector", "h".repeat(ForeignShape.MAX_LENGTH + 1)),
                image);
        rejects(inspector, rule, "imageFormats", Map.of("selector", "img", "nodePath", "/sites/a"), image);
        SeoTagsInspector seoTags = new SeoTagsInspector();
        rejects(seoTags, all(seoTags, Map.of()), "canonical", Map.of("editFrameSelector", "head"), Map.of());
    }

    @Test
    void seoTagIssuesNameTheirProblem() {
        SeoTagsInspector inspector = new SeoTagsInspector();
        Rule rule = all(inspector, Map.of());
        accepts(inspector, rule, "openGraph", Map.of(), Map.of("problem", "missing", "tag", "og:image"));
        accepts(inspector, rule, "canonical", Map.of(), Map.of());
        accepts(
                inspector,
                rule,
                "structuredDataValid",
                Map.of("selector", "script:nth-of-type(2)"),
                Map.of("problem", "missingProperties", "type", "Event", "properties", "startDate"));
        rejects(inspector, rule, "openGraph", Map.of(), Map.of("tag", "og:image"));
        rejects(inspector, rule, "openGraph", Map.of(), Map.of("problem", "tooLong", "tag", "og:image"));
        rejects(inspector, rule, "canonical", Map.of("selector", "head"), Map.of());
    }

    @Test
    void ecodesignMeasuresAreOverTheirLimit() {
        EcodesignInspector inspector = new EcodesignInspector();
        Rule rule = all(
                inspector,
                Map.of(
                        "maxBytes",
                        List.of("1000"),
                        "maxRequests",
                        List.of("10"),
                        "maxThirdPartyHosts",
                        List.of("5"),
                        "maxElements",
                        List.of("1500"),
                        "maxAssetBytes",
                        List.of("307200"),
                        "maxFonts",
                        List.of("2")));
        accepts(inspector, rule, "pageWeight", Map.of(), Map.of("totalBytes", "2000", "requests", "12"));
        rejects(inspector, rule, "pageWeight", Map.of(), Map.of("totalBytes", "500"));
        accepts(inspector, rule, "requests", Map.of(), Map.of("requests", "11", "max", "10"));
        rejects(inspector, rule, "requests", Map.of(), Map.of("requests", "9", "max", "10"));
        accepts(inspector, rule, "domSize", Map.of(), Map.of("elements", "1501", "max", "1500"));
        accepts(inspector, rule, "imageFormats", Map.of("selector", "img"), Map.of("url", "/a.jpg", "format", "JPEG"));
        rejects(inspector, rule, "imageFormats", Map.of(), Map.of("url", "/a.jpg", "format", "JPEG"));
    }

    @Test
    void geoPageIssuesCarryNoData() {
        GeoPageInspector inspector = new GeoPageInspector();
        Rule rule = all(inspector, Map.of());
        accepts(inspector, rule, "dateModified", Map.of(), Map.of());
        rejects(inspector, rule, "dateModified", Map.of(), Map.of("words", "12"));
        rejects(inspector, rule, "contentInInitialHtml", Map.of(), Map.of());
    }

    @Test
    void aMeasureOfARuleWithNoSettingIsRefused() {
        EcodesignInspector inspector = new EcodesignInspector();
        rejects(inspector, all(inspector, Map.of()), "requests", Map.of(), Map.of("requests", "11", "max", "10"));
    }
}
