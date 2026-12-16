package org.jahia.community.contentgovernance.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BundleMessagesTest {

    private static final String NNBSP = "\u202F";
    private static final String WORDS_EN = "{value, plural, one {# word} other {# words}}";
    private static final String WORDS_FR = "{value, plural, one {# mot} other {# mots}}";

    private static String fill(String template, String value, Locale locale) {
        return BundleMessages.fill(template, Map.of("value", value), locale);
    }

    @Test
    void englishUsesTheSingularForOneOnly() {
        assertEquals("0 words", fill(WORDS_EN, "0", Locale.ENGLISH));
        assertEquals("1 word", fill(WORDS_EN, "1", Locale.ENGLISH));
        assertEquals("2 words", fill(WORDS_EN, "2", Locale.ENGLISH));
    }

    @Test
    void frenchUsesTheSingularForZeroAndOne() {
        assertEquals("0 mot", fill(WORDS_FR, "0", Locale.FRENCH));
        assertEquals("1 mot", fill(WORDS_FR, "1", Locale.FRENCH));
        assertEquals("2 mots", fill(WORDS_FR, "2", Locale.FRENCH));
    }

    @Test
    void aLargeNumberIsFormattedForTheLocale() {
        assertEquals("1,234 words", fill(WORDS_EN, "1234", Locale.ENGLISH));
        assertEquals("1" + NNBSP + "234 mots", fill(WORDS_FR, "1234", Locale.FRENCH));
        assertEquals("1" + NNBSP + "234 Ko", fill("{value, number} Ko", "1234", Locale.FRENCH));
        assertEquals("1,234 KB", fill("{value, number} KB", "1234", Locale.ENGLISH));
    }

    @Test
    void digitsInATextArgumentAreWrittenAsTheyAre() {
        assertEquals(
                "/12345 in 2026",
                BundleMessages.fill("{url} in {year}", Map.of("url", "/12345", "year", "2026"), Locale.ENGLISH));
        assertEquals("12345", fill("{value}", "12345", Locale.FRENCH));
        assertEquals(
                "12345 and 12,345 words",
                BundleMessages.fill("{url} and " + WORDS_EN, Map.of("url", "12345", "value", "12345"), Locale.ENGLISH));
    }

    @Test
    void aTextValueIsWrittenAsItIs() {
        assertEquals("It's {x} and 'y'", fill("{value}", "It's {x} and 'y'", Locale.ENGLISH));
    }

    @Test
    void anApostropheIsWrittenAsItIs() {
        assertEquals(
                "L'élément 'select' d'un formulaire a 2 mots",
                fill("L'élément 'select' d'un formulaire a " + WORDS_FR, "2", Locale.FRENCH));
    }

    @Test
    void aMissingArgumentKeepsItsName() {
        assertEquals("2 words at {url}", fill(WORDS_EN + " at {url}", "2", Locale.ENGLISH));
    }

    @Test
    void aMalformedPatternIsWrittenAsItIs() {
        assertEquals("{value, plural, one {# word}", fill("{value, plural, one {# word}", "2", Locale.ENGLISH));
    }
}
