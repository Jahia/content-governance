package org.jahia.community.contentgovernance.graphql;

import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GqlCheckTest {

    @Test
    void theLabelFallsBackToEnglishThenToNullWhenJahiaGivesBackTheName() {
        Map<Locale, String> labels = Map.of(Locale.ENGLISH, "Pattern found", Locale.FRENCH, "Motif trouvé",
                Locale.GERMAN, "match", Locale.ITALIAN, " ");

        assertEquals("Motif trouvé", GqlCheck.label(labels::get, "match", Locale.FRENCH));
        assertEquals("Pattern found", GqlCheck.label(labels::get, "match", Locale.GERMAN));
        assertEquals("Pattern found", GqlCheck.label(labels::get, "match", Locale.ITALIAN));
        assertNull(GqlCheck.label(locale -> "match", "match", Locale.FRENCH));
        assertNull(GqlCheck.label(locale -> null, "match", Locale.ENGLISH));
    }
}
