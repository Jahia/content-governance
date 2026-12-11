package org.jahia.community.contentgovernance.inspectors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Target;
import org.junit.jupiter.api.Test;

class MessagesTest {

    static final List<Inspector> INSPECTORS = List.of(
            new RegexpInspector(),
            new SitemapInspector(),
            new AxeInspector(),
            new RichTextInspector(),
            new PageHtmlInspector(),
            new SeoMetadataInspector(),
            new SeoTagsInspector(),
            new ReadabilityInspector(),
            new LinksInspector(),
            new TranslationsInspector(),
            new TemplateLabelsInspector(),
            new EcodesignInspector(),
            new GeoPageInspector(),
            new GeoSiteInspector());

    private static final Map<String, List<String>> PROBLEMS = Map.of(
            "match", List.of("", RegexpInspector.MISSING),
            "invalidSitemap", List.of("unreachable", "status", "notSitemap", "noUrl"),
            "broken", List.of("missing", "notPublished", "status", "unreachable"),
            "openGraph", List.of("missing", "relativeUrl"),
            "structuredDataValid", List.of("notParsed", "missingProperties"),
            "robotsPresent", List.of("noUrl", "status", "unreachable"),
            "llmsPresent", List.of("noUrl", "status", "unreachable"));

    @Test
    void everyCheckHasAnEnglishMessageAndAFrenchOne() {
        for (Inspector inspector : INSPECTORS) {
            for (String checkId : inspector.checkIds()) {
                for (String problem : PROBLEMS.getOrDefault(checkId, List.of(""))) {
                    Issue issue = new Issue(
                            "rule",
                            checkId,
                            Target.node("node"),
                            problem.isEmpty() ? Map.of() : Map.of("problem", problem));
                    String english = inspector.messages().message(issue, Locale.ENGLISH);
                    String french = inspector.messages().message(issue, Locale.FRENCH);
                    assertFalse(
                            english.equals(checkId) || english.startsWith(checkId + "."),
                            inspector.ruleNodeType() + " has no message for " + checkId + " " + problem);
                    assertNotEquals(
                            english,
                            french,
                            inspector.ruleNodeType() + " has no French message for " + checkId + " " + problem);
                }
            }
        }
    }
}
