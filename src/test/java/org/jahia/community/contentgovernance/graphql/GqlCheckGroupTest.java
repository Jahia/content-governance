package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import java.util.Map;
import org.jahia.community.contentgovernance.graphql.Domains.GroupTexts;
import org.junit.jupiter.api.Test;

class GqlCheckGroupTest {

    @Test
    void theTitleFallsBackToEnglishThenToTheNameAsWordsThenToTheUuid() {
        GroupTexts texts = new GroupTexts("rich-text", Map.of("en", "Accessible rich texts", "fr", "Textes riches"));

        assertEquals("Textes riches", GqlCheckGroup.title(texts, "uuid", Locale.FRENCH));
        assertEquals("Accessible rich texts", GqlCheckGroup.title(texts, "uuid", Locale.GERMAN));
        assertEquals(
                "Rich text",
                GqlCheckGroup.title(
                        new GroupTexts("rich-text", Map.of("fr", "Textes riches")), "uuid", Locale.ENGLISH));
        assertEquals("uuid", GqlCheckGroup.title(GroupTexts.NONE, "uuid", Locale.ENGLISH));
    }

    @Test
    void aNameReadsAsWords() {
        assertEquals("Too short", GqlCheckGroup.humanize("tooShort"));
        assertEquals("Image alt", GqlCheckGroup.humanize("image-alt"));
        assertEquals("Meta description length", GqlCheckGroup.humanize("contentgovernance:metaDescriptionLength"));
        assertEquals("About in titles", GqlCheckGroup.humanize("about_in.titles"));
    }
}
