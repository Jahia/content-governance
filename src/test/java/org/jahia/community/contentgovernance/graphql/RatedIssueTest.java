package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.jahia.community.contentgovernance.core.CheckGroupLoader;
import org.junit.jupiter.api.Test;

class RatedIssueTest {

    private static final ServerInspector INSPECTOR = new ServerInspector() {
        @Override
        public Set<String> groupNodeTypes() {
            return Set.of("test:group");
        }

        @Override
        public List<String> checkIds() {
            return List.of("a", "b", "weight");
        }

        @Override
        public IssueMessages messages() {
            return (issue, locale) -> issue.checkId();
        }

        @Override
        public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
            return List.of();
        }
    };

    private static Issue issue(String groupUuid, String checkId) {
        return new Issue(groupUuid, checkId, Target.node("page"), Map.of());
    }

    private static List<StoredAudit> audit(Issue... issues) {
        return List.of(new StoredAudit(stamp(Origin.SERVER, "2026-12-08T10:00:00Z"), List.of(issues)));
    }

    @Test
    void takesTheSeverityThatTheGroupGivesTheCheckNow() {
        CheckGroup group = new CheckGroup(
                "group",
                "test:group",
                INSPECTOR,
                Scope.MAIN_RESOURCE,
                Map.of("a", new Fixed(Severity.MINOR), "b", new Fixed(Severity.MAJOR)),
                Map.of(),
                "domain",
                null);

        List<RatedIssue> rated = RatedIssue.rate(List.of(group), audit(issue("group", "a"), issue("group", "b")));

        assertEquals(
                List.of(Severity.MINOR, Severity.MAJOR),
                rated.stream().map(RatedIssue::severity).toList());
    }

    @Test
    void hidesTheIssuesOfADisabledCheckOrOfAGroupThatIsGone() {
        CheckGroup group = new CheckGroup(
                "group",
                "test:group",
                INSPECTOR,
                Scope.MAIN_RESOURCE,
                Map.of("a", new Fixed(Severity.MAJOR)),
                Map.of(),
                "domain",
                null);

        List<RatedIssue> rated = RatedIssue.rate(
                List.of(group), audit(issue("group", "a"), issue("group", "disabled"), issue("gone", "a")));

        assertEquals(List.of("a"), rated.stream().map(r -> r.issue().checkId()).toList());
    }

    @Test
    void ratesAStoredIssueOfANumericCheckFromItsMeasureAgainstTheThresholdsOfTheGroupNow() {
        List<StoredAudit> audits = List.of(new StoredAudit(
                stamp(Origin.SERVER, "2026-12-08T10:00:00Z"), List.of(weight("1600"), weight("3000"), weight("6000"))));

        assertEquals(
                List.of(Severity.MINOR, Severity.MINOR, Severity.MAJOR),
                RatedIssue.rate(List.of(weightGroup(1500L, 5000L)), audits).stream()
                        .map(RatedIssue::severity)
                        .toList());
        assertEquals(
                List.of(Severity.MINOR, Severity.MAJOR),
                RatedIssue.rate(List.of(weightGroup(2000L, 5000L)), audits).stream()
                        .map(RatedIssue::severity)
                        .toList());
        assertEquals(
                List.of(Severity.MAJOR),
                RatedIssue.rate(List.of(weightGroup(null, 5000L)), audits).stream()
                        .map(RatedIssue::severity)
                        .toList());
    }

    private static CheckGroup weightGroup(Long minor, Long major) {
        return new CheckGroup(
                "group",
                "test:group",
                INSPECTOR,
                Scope.MAIN_RESOURCE,
                Map.of("weight", new Graded(Direction.MAX, minor, major)),
                Map.of(),
                "domain",
                null);
    }

    private static Issue weight(String bytes) {
        return new Issue("group", "weight", Target.node("page"), Map.of("value", bytes));
    }

    @Test
    void marksTheIssuesOfAGroupThatFailedInTheLatestAuditOfTheirOrigin() {
        CheckGroup kept = new CheckGroup(
                "kept",
                "test:group",
                INSPECTOR,
                Scope.MAIN_RESOURCE,
                Map.of("a", new Fixed(Severity.MAJOR)),
                Map.of(),
                "domain",
                null);
        CheckGroup fresh = new CheckGroup(
                "fresh",
                "test:group",
                INSPECTOR,
                Scope.MAIN_RESOURCE,
                Map.of("a", new Fixed(Severity.MAJOR)),
                Map.of(),
                "domain",
                null);
        Stamp older = stamp(Origin.SERVER, "2026-12-01T10:00:00Z");
        Stamp latest = stamp(Origin.SERVER, "2026-12-08T10:00:00Z");
        Stamp foreign = stamp(Origin.FOREIGN, "2026-12-09T10:00:00Z");

        List<RatedIssue> rated = RatedIssue.rate(
                List.of(kept, fresh),
                List.of(
                        new StoredAudit(older, List.of(issue("kept", "a"))),
                        new StoredAudit(latest, List.of(issue("fresh", "a")), Set.of("kept")),
                        new StoredAudit(foreign, List.of(issue("kept", "a")))));

        assertEquals(
                List.of(true, false, false),
                rated.stream().map(RatedIssue::groupFailed).toList());
    }

    @Test
    void aSiteThatAGroupNewlyExcludesReadsNoneOfItsStoredIssues() {
        CheckGroup group = new CheckGroup(
                "group",
                "test:group",
                INSPECTOR,
                Scope.MAIN_RESOURCE,
                Map.of("a", new Fixed(Severity.MAJOR)),
                Map.of(),
                "domain",
                null);
        List<StoredAudit> audits =
                List.of(new StoredAudit(stamp(Origin.SERVER, "2026-12-08T10:00:00Z"), List.of(issue("group", "a"))));

        assertEquals(
                1,
                RatedIssue.rate(groupsOf("luxe", List.of("digitall"), group), audits)
                        .size());
        assertEquals(List.of(), RatedIssue.rate(groupsOf("luxe", List.of("digitall", "luxe"), group), audits));
    }

    private static List<CheckGroup> groupsOf(String siteKey, List<String> excludedSites, CheckGroup group) {
        return CheckGroupLoader.appliesTo(CheckGroupLoader.SYSTEM_SITE, excludedSites, siteKey)
                ? List.of(group)
                : List.of();
    }

    private static Stamp stamp(Origin origin, String at) {
        return new Stamp("site", "page", "en", origin, "alice", origin + at, Instant.parse(at));
    }
}
