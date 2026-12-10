package org.jahia.community.contentgovernance.core;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class SeverityChoiceListTest {

    @Test
    void labelsEveryValueInEnglishAndInFrench() {
        for (String value : SeverityChoiceList.VALUES) {
            String english = SeverityChoiceList.label(value, Locale.ENGLISH);
            assertNotEquals(value, english);
            assertNotEquals(english, SeverityChoiceList.label(value, Locale.FRENCH));
        }
    }

    @Test
    void fallsBackToEnglishThenToTheValue() {
        assertEquals("Major: must be fixed", SeverityChoiceList.label("major", Locale.GERMAN));
        assertEquals("unknown", SeverityChoiceList.label("unknown", Locale.ENGLISH));
    }
}
