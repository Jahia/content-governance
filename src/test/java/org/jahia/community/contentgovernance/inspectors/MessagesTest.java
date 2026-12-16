package org.jahia.community.contentgovernance.inspectors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Target;
import org.junit.jupiter.api.Test;

class MessagesTest {

    static final List<Inspector> INSPECTORS = List.of(
            new SiteInspector(),
            new AxeInspector(),
            new SeoInspector(),
            new ReadabilityInspector(),
            new LinksInspector(),
            new TranslationsInspector(),
            new EcodesignInspector());

    private static final Map<String, List<String>> PROBLEMS = Map.of(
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
                            "group",
                            checkId,
                            Target.node("node"),
                            problem.isEmpty() ? Map.of() : Map.of("problem", problem));
                    String english = inspector.messages().message(issue, Locale.ENGLISH);
                    String french = inspector.messages().message(issue, Locale.FRENCH);
                    assertFalse(
                            english.equals(checkId) || english.startsWith(checkId + "."),
                            inspector.getClass().getSimpleName() + " has no message for " + checkId + " " + problem);
                    assertNotEquals(
                            english,
                            french,
                            inspector.getClass().getSimpleName() + " has no French message for " + checkId + " "
                                    + problem);
                }
            }
        }
    }

    @Test
    void aCountAgreesWithItsNounInEnglishAndInFrench() {
        counts(new SeoInspector(), "titleTooShort", Locale.ENGLISH, "0 characters,", "1 character,", "2 characters,");
        counts(new SeoInspector(), "titleTooShort", Locale.FRENCH, "0 caractère,", "1 caractère,", "2 caractères,");
        counts(new ReadabilityInspector(), "thinContent", Locale.ENGLISH, "0 words,", "1 word,", "2 words,");
        counts(new ReadabilityInspector(), "thinContent", Locale.FRENCH, "0 mot,", "1 mot,", "2 mots,");
        counts(new EcodesignInspector(), "requests", Locale.ENGLISH, "0 requests,", "1 request,", "2 requests,");
        counts(new EcodesignInspector(), "requests", Locale.FRENCH, "0 requête,", "1 requête,", "2 requêtes,");
    }

    @Test
    void everyCountOfEveryMessageIsFilled() {
        for (Inspector inspector : INSPECTORS) {
            for (String checkId : inspector.checkIds()) {
                for (String problem : PROBLEMS.getOrDefault(checkId, List.of(""))) {
                    for (int count = 0; count < 3; count++) {
                        String n = String.valueOf(count);
                        Map<String, String> data = new HashMap<>(
                                Map.of("value", n, "words", n, "headings", n, "threshold", n, "sentence", "A b."));
                        if (!problem.isEmpty()) {
                            data.put("problem", problem);
                        }
                        Issue issue = new Issue("group", checkId, Target.node("node"), data);
                        for (Locale locale : List.of(Locale.ENGLISH, Locale.FRENCH)) {
                            String message = inspector.messages().message(issue, locale);
                            assertFalse(message.contains("plural,"), checkId + " " + locale + ": " + message);
                        }
                    }
                }
            }
        }
    }

    private static void counts(Inspector inspector, String checkId, Locale locale, String... expected) {
        for (int count = 0; count < expected.length; count++) {
            Issue issue = new Issue(
                    "group", checkId, Target.node("node"), Map.of("value", String.valueOf(count), "threshold", "5"));
            String message = inspector.messages().message(issue, locale);
            assertTrue(message.contains(expected[count]), message);
        }
    }
}
