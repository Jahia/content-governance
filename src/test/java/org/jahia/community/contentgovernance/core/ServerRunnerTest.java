package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Replacement;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.junit.jupiter.api.Test;

class ServerRunnerTest {

    private record TestInspector(String ruleNodeType, boolean fails) implements ServerInspector {
        @Override
        public Set<String> ruleNodeTypes() {
            return Set.of(ruleNodeType);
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
        public List<Issue> inspect(List<Rule> rules, List<Subject> subjects) {
            if (fails) {
                throw new IllegalStateException("broken");
            }
            return rules.stream()
                    .map(rule -> new Issue(rule.uuid(), "check", Target.node("node"), Map.of()))
                    .toList();
        }
    }

    private static Rule rule(String uuid, ServerInspector inspector) {
        return new Rule(
                uuid, "test:rule", inspector, Map.of("check", new Fixed(Severity.MAJOR)), Map.of(), List.of(), null);
    }

    @Test
    void aFailingInspectorFailsItsRulesOnly() {
        TestInspector working = new TestInspector("test:working", false);
        TestInspector broken = new TestInspector("test:broken", true);

        ServerRunner.Run run =
                ServerRunner.run(List.of(rule("ok", working), rule("ko-1", broken), rule("ko-2", broken)), List.of());

        assertEquals(Set.of("ok"), run.ruleUuids());
        assertEquals(Set.of("ko-1", "ko-2"), run.failedRuleUuids());
        assertEquals(List.of("ok"), run.issues().stream().map(Issue::ruleUuid).toList());
    }

    @Test
    void theReplacementKeepsTheIssuesOfTheFailedRules() {
        ServerRunner.Run run = ServerRunner.run(List.of(rule("ko", new TestInspector("test:broken", true))), List.of());

        Replacement replacement =
                run.replacement(new Stamp("site", "page", "en", Origin.SERVER, "alice", "audit", Instant.EPOCH));

        assertEquals(Set.of(), replacement.ruleUuids());
        assertEquals(Set.of("ko"), replacement.failedRuleUuids());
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
