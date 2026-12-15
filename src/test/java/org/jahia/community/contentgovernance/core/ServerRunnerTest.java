package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Replacement;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.junit.jupiter.api.Test;

class ServerRunnerTest {

    private record TestInspector(String groupNodeType, boolean fails) implements ServerInspector {
        @Override
        public Set<String> groupNodeTypes() {
            return Set.of(groupNodeType);
        }

        @Override
        public Scope scope() {
            return Scope.MAIN_RESOURCE;
        }

        @Override
        public List<String> checkIds() {
            return List.of("check");
        }

        @Override
        public IssueMessages messages() {
            return (issue, locale) -> issue.checkId();
        }

        @Override
        public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
            if (fails) {
                throw new IllegalStateException("broken");
            }
            return groups.stream()
                    .map(group -> new Issue(group.uuid(), "check", Target.node("node"), Map.of()))
                    .toList();
        }
    }

    private static CheckGroup group(String uuid, ServerInspector inspector) {
        return new CheckGroup(
                uuid, "test:group", inspector, Map.of("check", new Fixed(Severity.MAJOR)), Map.of(), List.of(), null);
    }

    @Test
    void aFailingInspectorFailsItsGroupsOnly() {
        TestInspector working = new TestInspector("test:working", false);
        TestInspector broken = new TestInspector("test:broken", true);

        ServerRunner.Run run = ServerRunner.run(
                List.of(group("ok", working), group("ko-1", broken), group("ko-2", broken)), List.of());

        assertEquals(Set.of("ok"), run.groupUuids());
        assertEquals(Set.of("ko-1", "ko-2"), run.failedGroupUuids());
        assertEquals(List.of("ok"), run.issues().stream().map(Issue::groupUuid).toList());
    }

    @Test
    void theReplacementKeepsTheIssuesOfTheFailedGroups() {
        ServerRunner.Run run =
                ServerRunner.run(List.of(group("ko", new TestInspector("test:broken", true))), List.of());

        Replacement replacement =
                run.replacement(new Stamp("site", "page", "en", Origin.SERVER, "alice", "audit", Instant.EPOCH));

        assertEquals(Set.of(), replacement.groupUuids());
        assertEquals(Set.of("ko"), replacement.failedGroupUuids());
    }

    @Test
    void aDraftKeepsTheIssuesOfItsNodeOnly() {
        Issue own = new Issue("r", "check", Target.node("node"), Map.of());
        Issue child = new Issue("r", "check", Target.node("child"), Map.of());
        ServerRunner.Run run = new ServerRunner.Run(List.of(own, child), Set.of("r"), Set.of());

        assertEquals(List.of(own), run.draft(List.of(), "node").issues());
        assertEquals(List.of(), run.draft(List.of(), null).issues());
    }
}
