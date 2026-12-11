package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.graphql.Domains.RuleTexts;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GqlRuleTest {

    @Test
    void theTitleFallsBackToEnglishThenToTheNameAsWordsThenToTheUuid() {
        RuleTexts texts = new RuleTexts("rich-text", Map.of("en", "Accessible rich texts", "fr", "Textes riches"),
                Map.of());

        assertEquals("Textes riches", GqlRule.title(texts, "uuid", Locale.FRENCH));
        assertEquals("Accessible rich texts", GqlRule.title(texts, "uuid", Locale.GERMAN));
        assertEquals("Rich text", GqlRule.title(new RuleTexts("rich-text", Map.of("fr", "Textes riches"), Map.of()),
                "uuid", Locale.ENGLISH));
        assertEquals("uuid", GqlRule.title(RuleTexts.NONE, "uuid", Locale.ENGLISH));
    }

    @Test
    void theAdviceFallsBackToEnglishThenToNull() {
        Map<String, String> advices = Map.of("en", "Give every image a text alternative");

        assertEquals("Give every image a text alternative", Domains.title(advices, Locale.FRENCH));
        assertNull(Domains.title(Map.of("fr", "Conseil"), Locale.ENGLISH));
    }

    @Test
    void aNameReadsAsWords() {
        assertEquals("Too short", GqlRule.humanize("tooShort"));
        assertEquals("Image alt", GqlRule.humanize("image-alt"));
        assertEquals("Meta description length rule", GqlRule.humanize("contentgovernance:metaDescriptionLengthRule"));
        assertEquals("About in titles", GqlRule.humanize("about_in.titles"));
    }
}
