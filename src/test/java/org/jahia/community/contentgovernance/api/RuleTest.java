package org.jahia.community.contentgovernance.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.junit.jupiter.api.Test;

class RuleTest {

    private static final ServerInspector INSPECTOR = new ServerInspector() {
        @Override
        public Set<String> ruleNodeTypes() {
            return Set.of("test:rule");
        }

        @Override
        public Scope scope() {
            return Scope.MAIN_RESOURCE;
        }

        @Override
        public List<String> checkIds() {
            return List.of("severe", "weight");
        }

        @Override
        public IssueMessages messages() {
            return (issue, locale) -> issue.checkId();
        }

        @Override
        public List<Issue> inspect(List<Rule> rules, List<Subject> subjects) {
            return List.of();
        }
    };

    private static Graded max(Long minor, Long major) {
        return new Graded(Direction.MAX, minor, major);
    }

    private static Graded min(Long minor, Long major) {
        return new Graded(Direction.MIN, minor, major);
    }

    private static Severity rate(Check check, String value) {
        return check.rate(Map.of(Rule.VALUE, value));
    }

    private static Rule rule() {
        return new Rule(
                "rule",
                "test:rule",
                INSPECTOR,
                Map.of("severe", new Fixed(Severity.MINOR), "weight", max(1500L, 5000L)),
                Map.of(),
                List.of(),
                null);
    }

    @Test
    void aMaxCheckRatesAValueOverItsThresholds() {
        Graded check = max(1500L, 5000L);

        assertEquals(Severity.MAJOR, rate(check, "5001"));
        assertEquals(Severity.MINOR, rate(check, "5000"));
        assertEquals(Severity.MINOR, rate(check, "1501"));
        assertNull(rate(check, "1500"));
        assertNull(rate(check, "10"));
    }

    @Test
    void aMinCheckRatesAValueUnderItsThresholds() {
        Graded check = min(60L, 30L);

        assertEquals(Severity.MAJOR, rate(check, "29"));
        assertEquals(Severity.MINOR, rate(check, "30"));
        assertEquals(Severity.MINOR, rate(check, "59"));
        assertNull(rate(check, "60"));
        assertNull(rate(check, "80"));
    }

    @Test
    void aLevelWithNoThresholdIsOff() {
        assertNull(rate(max(null, 5000L), "3000"));
        assertEquals(Severity.MAJOR, rate(max(null, 5000L), "6000"));
        assertEquals(Severity.MINOR, rate(max(1500L, null), "6000"));
        assertThrows(IllegalArgumentException.class, () -> max(null, null));
    }

    @Test
    void aMajorThresholdStricterThanTheMinorOneLeavesTheMinorOneUnused() {
        Graded check = max(5000L, 1500L);

        assertEquals(Severity.MAJOR, rate(check, "6000"));
        assertEquals(Severity.MAJOR, rate(check, "3000"));
        assertNull(rate(check, "1000"));
        assertEquals(1500L, check.threshold());
    }

    @Test
    void equalThresholdsRateAValuePastThemMajor() {
        Graded check = max(1500L, 1500L);

        assertEquals(Severity.MAJOR, rate(check, "1501"));
        assertNull(rate(check, "1500"));
        assertEquals(1500L, check.threshold());
    }

    @Test
    void anAuditReportsAgainstTheThresholdThatAValuePassesFirst() {
        assertEquals(1500L, max(1500L, 5000L).threshold());
        assertEquals(5000L, max(null, 5000L).threshold());
        assertEquals(60L, min(60L, 30L).threshold());
        assertEquals(60L, min(30L, 60L).threshold());
        assertEquals(1500L, rule().threshold("weight"));
        assertNull(rule().threshold("severe"));
        assertNull(rule().threshold("disabled"));
    }

    @Test
    void anIssueWithNoMeasureIsHidden() {
        assertNull(max(1500L, 5000L).rate(Map.of()));
        assertNull(rate(max(1500L, 5000L), "heavy"));
        assertNull(rate(max(1500L, 5000L), "6000.5"));
    }

    @Test
    void aFixedCheckIgnoresTheData() {
        assertEquals(Severity.MINOR, rate(new Fixed(Severity.MINOR), "1"));
        assertEquals(Severity.MAJOR, new Fixed(Severity.MAJOR).rate(Map.of()));
    }

    @Test
    void aRuleRatesAnIssueWithItsCheckAndHidesOneOfACheckItDoesNotEnable() {
        Rule rule = rule();

        assertEquals(Severity.MINOR, rule.severity("severe", Map.of(Rule.VALUE, "1")));
        assertEquals(Severity.MAJOR, rule.severity("weight", Map.of(Rule.VALUE, "6000")));
        assertNull(rule.severity("weight", Map.of(Rule.VALUE, "1000")));
        assertNull(rule.severity("disabled", Map.of()));
        assertTrue(rule.isEnabled("severe"));
        assertTrue(rule.isEnabled("weight"));
        assertFalse(rule.isEnabled("disabled"));
    }
}
