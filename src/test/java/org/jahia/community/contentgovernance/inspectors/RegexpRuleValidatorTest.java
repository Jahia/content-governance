package org.jahia.community.contentgovernance.inspectors;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegexpRuleValidatorTest {

    @Test
    void acceptsAPatternThatRunsInLinearTime() {
        assertNull(RegexpRuleValidator.error("(?i)\\b(click here|read more)\\b"));
        assertNull(RegexpRuleValidator.error("(.*a){31}"));
        assertNull(RegexpRuleValidator.error(null));
    }

    @Test
    void refusesWhatRe2jCannotRun() {
        for (String pattern : new String[]{"(\\w+)\\s\\1", "foo(?=bar)", "(?<!x)y", "(?x)a b", "a{2000}", "("}) {
            assertNotNull(RegexpRuleValidator.error(pattern), pattern);
        }
    }

    @Test
    void namesTheErrorInTheLanguageOfTheContributor() {
        String english = RegexpRuleValidator.message("missing closing )", Locale.ENGLISH);
        String french = RegexpRuleValidator.message("missing closing )", Locale.FRENCH);

        assertTrue(english.startsWith("The pattern is not valid: missing closing )"), english);
        assertTrue(french.startsWith("Le motif n'est pas valide : missing closing )"), french);
    }
}
