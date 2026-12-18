package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Target;
import org.junit.jupiter.api.Test;

class ForeignRunnerTest {

    private static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-12-07T10:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MovableClock clock = new MovableClock();
    private final ForeignRunner runner = new ForeignRunner(clock);
    private static final String CHECK_ID = ShapeInspector.CHECK_ID;

    private final CheckGroup group = new CheckGroup(
            "group-1",
            "test:foreignGroup",
            new ShapeInspector(),
            Scope.MAIN_RESOURCE,
            Map.of(CHECK_ID, new Fixed(Severity.MAJOR)),
            Map.of(),
            "domain",
            null);
    private final ForeignAudit audit = runner.open("alice", "site", "page-1", "en", "v1", List.of(group));

    private static final String NODE_UUID = "6f4bc852-6bf5-4637-b0cd-03112d241103";

    private static final Set<String> RAN = Set.of("group-1");

    private static final Map<String, String> WELL_FORMED = Map.of("shape", "well formed");

    private static Issue issue(String groupUuid, String shape) {
        return new Issue(groupUuid, CHECK_ID, Target.node(NODE_UUID), Map.of("shape", shape));
    }

    private List<Issue> accept(String token, String user, String version, Issue... issues) {
        return runner.accept(audit.id(), token, user, version, List.of(issues), RAN, Set.of(), List.of(group));
    }

    @Test
    void acceptsTheIssuesOnce() {
        List<Issue> accepted = accept(audit.token(), "alice", "v1", issue("group-1", "well formed"));

        assertEquals(1, accepted.size());
        assertThrows(ForeignAuditRejectedException.class, () -> accept(audit.token(), "alice", "v1"));
    }

    @Test
    void keepsTheFirstIssuesOfACheck() {
        Issue[] issues = IntStream.range(0, 150)
                .mapToObj(i -> new Issue(
                        "group-1", CHECK_ID, Target.node(NODE_UUID), Map.of("shape", "well formed", "n", "" + i)))
                .toArray(Issue[]::new);

        List<Issue> accepted = accept(audit.token(), "alice", "v1", issues);

        assertEquals(List.of(issues).subList(0, 100), accepted);
    }

    @Test
    void cutsEachCheckOfEachGroupApart() {
        CheckGroup second = new CheckGroup(
                "group-2",
                "test:foreignGroup",
                new ShapeInspector(),
                Scope.MAIN_RESOURCE,
                Map.of(CHECK_ID, new Fixed(Severity.MAJOR)),
                Map.of(),
                "domain",
                null);
        ForeignAudit both = runner.open("alice", "site", "page-1", "en", "v1", List.of(group, second));
        List<Issue> issues = IntStream.range(0, 120)
                .boxed()
                .flatMap(i -> Stream.of(
                        new Issue(
                                "group-1",
                                CHECK_ID,
                                Target.node(NODE_UUID),
                                Map.of("shape", "well formed", "n", "" + i)),
                        new Issue(
                                "group-2",
                                CHECK_ID,
                                Target.node(NODE_UUID),
                                Map.of("shape", "well formed", "n", "" + i))))
                .toList();

        List<Issue> accepted = runner.accept(
                both.id(),
                both.token(),
                "alice",
                "v1",
                issues,
                Set.of("group-1", "group-2"),
                Set.of(),
                List.of(group, second));

        assertEquals(issues.subList(0, 200), accepted);
    }

    @Test
    void rejectsACheckThatIsNotEnabled() {
        Issue disabled = new Issue("group-1", "other", Target.node(NODE_UUID), WELL_FORMED);
        assertThrows(ForeignAuditRejectedException.class, () -> accept(audit.token(), "alice", "v1", disabled));
    }

    @Test
    void acceptsNoIssueAsEveryGroupPassing() {
        assertTrue(accept(audit.token(), "alice", "v1").isEmpty());
    }

    @Test
    void rejectsAWrongToken() {
        assertThrows(ForeignAuditRejectedException.class, () -> accept("forged", "alice", "v1"));
        assertThrows(ForeignAuditRejectedException.class, () -> accept(null, "alice", "v1"));
    }

    @Test
    void rejectsAnotherUser() {
        assertThrows(ForeignAuditRejectedException.class, () -> accept(audit.token(), "mallory", "v1"));
    }

    @Test
    void rejectsAnExpiredAudit() {
        clock.now = clock.now.plus(ForeignRunner.LIFETIME).plusSeconds(1);

        assertThrows(ForeignAuditRejectedException.class, () -> accept(audit.token(), "alice", "v1"));
    }

    @Test
    void rejectsIssuesOnAChangedVersion() {
        assertThrows(ForeignAuditRejectedException.class, () -> accept(audit.token(), "alice", "v2"));
    }

    @Test
    void rejectsAGroupThatIsGoneSinceTheAuditOpened() {
        assertThrows(
                ForeignAuditRejectedException.class,
                () -> runner.accept(
                        audit.id(),
                        audit.token(),
                        "alice",
                        "v1",
                        List.of(issue("group-1", "well formed")),
                        RAN,
                        Set.of(),
                        List.of()));
    }

    @Test
    void rejectsAnUnexpectedGroup() {
        assertThrows(
                ForeignAuditRejectedException.class,
                () -> accept(audit.token(), "alice", "v1", issue("group-2", "well formed")));
    }

    @Test
    void rejectsAMalformedIssueAndKeepsTheAuditOpen() {
        assertThrows(
                ForeignAuditRejectedException.class,
                () -> accept(audit.token(), "alice", "v1", issue("group-1", "junk")));

        assertEquals(
                1,
                accept(audit.token(), "alice", "v1", issue("group-1", "well formed"))
                        .size());
    }

    @Test
    void rejectsAnIssueOutOfBoundsAndKeepsTheAuditOpen() {
        String longProperty = "p".repeat(ForeignRunner.MAX_PROPERTY + 1);
        Map<String, String> tooManyEntries = new HashMap<>();
        for (int i = 0; i <= ForeignRunner.MAX_ENTRIES; i++) {
            tooManyEntries.put("k" + i, "v");
        }
        List<Issue> outOfBounds = List.of(
                new Issue("group-1", CHECK_ID, Target.node("page-1"), WELL_FORMED),
                new Issue("group-1", "c".repeat(ForeignRunner.MAX_KEY + 1), Target.node(NODE_UUID), WELL_FORMED),
                new Issue("group-1", CHECK_ID, Target.property(NODE_UUID, longProperty, "en"), WELL_FORMED),
                new Issue(
                        "group-1",
                        CHECK_ID,
                        Target.property(NODE_UUID, "text", "l".repeat(ForeignRunner.MAX_LANGUAGE + 1)),
                        WELL_FORMED),
                new Issue("group-1", CHECK_ID, new Target(NODE_UUID, null, null, tooManyEntries), WELL_FORMED),
                new Issue(
                        "group-1",
                        CHECK_ID,
                        Target.node(NODE_UUID),
                        Map.of("shape", "well formed", "html", "v".repeat(ForeignRunner.MAX_VALUE + 1))));
        for (Issue issue : outOfBounds) {
            assertThrows(ForeignAuditRejectedException.class, () -> accept(audit.token(), "alice", "v1", issue));
        }

        assertEquals(
                1,
                accept(audit.token(), "alice", "v1", issue("group-1", "well formed"))
                        .size());
    }

    @Test
    void rejectsAnUnknownAudit() {
        assertThrows(
                ForeignAuditRejectedException.class,
                () -> runner.accept("nope", audit.token(), "alice", "v1", List.of(), RAN, Set.of(), List.of(group)));
    }

    @Test
    void acceptsAFailedGroupWithNoIssue() {
        assertTrue(runner.accept(
                        audit.id(),
                        audit.token(),
                        "alice",
                        "v1",
                        List.of(),
                        Set.of(),
                        Set.of("group-1"),
                        List.of(group))
                .isEmpty());
    }

    @Test
    void rejectsAFailedGroupThatHasIssuesOrThatTheAuditDoesNotExpect() {
        assertThrows(
                ForeignAuditRejectedException.class,
                () -> runner.accept(
                        audit.id(),
                        audit.token(),
                        "alice",
                        "v1",
                        List.of(issue("group-1", "well formed")),
                        Set.of(),
                        Set.of("group-1"),
                        List.of(group)));
        assertThrows(
                ForeignAuditRejectedException.class,
                () -> runner.accept(
                        audit.id(), audit.token(), "alice", "v1", List.of(), RAN, Set.of("group-2"), List.of(group)));
    }

    @Test
    void rejectsAGroupReportedNeitherAsRanNorAsFailed() {
        assertThrows(
                ForeignAuditRejectedException.class,
                () -> runner.accept(
                        audit.id(), audit.token(), "alice", "v1", List.of(), Set.of(), Set.of(), List.of(group)));
    }

    @Test
    void rejectsAGroupReportedAsRanAndAsFailed() {
        assertThrows(
                ForeignAuditRejectedException.class,
                () -> runner.accept(audit.id(), audit.token(), "alice", "v1", List.of(), RAN, RAN, List.of(group)));
    }

    @Test
    void acceptsAgainAnAuditReopenedAfterItsIssuesCouldNotBeStored() {
        accept(audit.token(), "alice", "v1");
        runner.reopen(audit);

        assertEquals(
                1,
                accept(audit.token(), "alice", "v1", issue("group-1", "well formed"))
                        .size());
    }

    @Test
    void startsTheAuditWhenItOpens() {
        clock.now = clock.now.plusSeconds(90);
        ForeignAudit later = runner.open("alice", "site", "page-1", "en", "v1", List.of(group));

        assertEquals(clock.now, later.startedAt());
        assertEquals(clock.now.plus(ForeignRunner.LIFETIME), later.expiresAt());
    }
}
