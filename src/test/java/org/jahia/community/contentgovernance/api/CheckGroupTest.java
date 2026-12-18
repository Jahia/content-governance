package org.jahia.community.contentgovernance.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.junit.jupiter.api.Test;

class CheckGroupTest {

    private static final ServerInspector INSPECTOR = new ServerInspector() {
        @Override
        public Set<String> groupNodeTypes() {
            return Set.of("test:group");
        }

        @Override
        public List<String> checkIds() {
            return List.of("severe", "weight", "words");
        }

        @Override
        public IssueMessages messages() {
            return BundleMessages.of(CheckGroupTest.class, "messages.ecodesign", issue -> "pageWeight");
        }

        @Override
        public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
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
        return check.rate(Map.of(CheckGroup.VALUE, value));
    }

    private static CheckGroup group() {
        return new CheckGroup(
                "group",
                "test:group",
                INSPECTOR,
                Scope.MAIN_RESOURCE,
                Map.of("severe", new Fixed(Severity.MINOR), "weight", max(1500L, 5000L)),
                Map.of(),
                "domain",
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
        assertEquals(1500L, group().threshold("weight"));
        assertNull(group().threshold("severe"));
        assertNull(group().threshold("disabled"));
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
    void anAuditReportsAValuePastTheThresholdThatAValuePassesFirst() {
        CheckGroup group = group();

        assertTrue(group.reports("weight", 1501));
        assertFalse(group.reports("weight", 1500));
        assertFalse(group.reports("severe", 6000));
        assertFalse(group.reports("disabled", 6000));
    }

    @Test
    void aMessagePrintsTheThresholdThatTheIssuePassesNow() {
        CheckGroup group = group();

        assertEquals("The page downloads 1,600 KB, more than 1,500 KB.", group.message(weight("1600"), Locale.ENGLISH));
        assertEquals("The page downloads 6,000 KB, more than 5,000 KB.", group.message(weight("6000"), Locale.ENGLISH));
    }

    private static Issue weight(String bytes) {
        return new Issue("group", "weight", Target.node("page"), Map.of(CheckGroup.VALUE, bytes));
    }

    @Test
    void aPageGroupHasADomainAndASiteGroupHasNone() {
        Map<String, Check> checks = Map.of("severe", new Fixed(Severity.MINOR));
        assertNull(new CheckGroup("group", "test:group", INSPECTOR, Scope.SITE, checks, Map.of(), null, null).domain());
        assertThrows(
                IllegalArgumentException.class,
                () -> new CheckGroup("group", "test:group", INSPECTOR, Scope.SITE, checks, Map.of(), "domain", null));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CheckGroup(
                        "group", "test:group", INSPECTOR, Scope.MAIN_RESOURCE, checks, Map.of(), null, null));
    }

    @Test
    void aGroupRatesAnIssueWithItsCheckAndHidesOneOfACheckItDoesNotEnable() {
        CheckGroup group = group();

        assertEquals(Severity.MINOR, group.severity("severe", Map.of(CheckGroup.VALUE, "1")));
        assertEquals(Severity.MAJOR, group.severity("weight", Map.of(CheckGroup.VALUE, "6000")));
        assertNull(group.severity("weight", Map.of(CheckGroup.VALUE, "1000")));
        assertNull(group.severity("disabled", Map.of()));
        assertTrue(group.isEnabled("severe"));
        assertTrue(group.isEnabled("weight"));
        assertFalse(group.isEnabled("disabled"));
    }
}
