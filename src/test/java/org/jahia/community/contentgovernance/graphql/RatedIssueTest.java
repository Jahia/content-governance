package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.jahia.community.contentgovernance.core.RuleLoader;
import org.junit.jupiter.api.Test;

class RatedIssueTest {

    private static final ServerInspector INSPECTOR = new ServerInspector() {
        @Override
        public String ruleNodeType() {
            return "test:rule";
        }

        @Override
        public Scope scope() {
            return Scope.MAIN_RESOURCE;
        }

        @Override
        public List<String> checkIds() {
            return List.of("a", "b");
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

    private static Issue issue(String ruleUuid, String checkId) {
        return new Issue(ruleUuid, checkId, Target.node("page"), Map.of());
    }

    @Test
    void takesTheSeverityThatTheRuleGivesTheCheckNow() {
        Rule rule = new Rule("rule", INSPECTOR, Map.of("a", Severity.MINOR, "b", Severity.MAJOR), Map.of());

        List<RatedIssue> rated = RatedIssue.rateDraft(List.of(rule), List.of(issue("rule", "a"), issue("rule", "b")));

        assertEquals(
                List.of(Severity.MINOR, Severity.MAJOR),
                rated.stream().map(RatedIssue::severity).toList());
    }

    @Test
    void hidesTheIssuesOfADisabledCheckOrOfARuleThatIsGone() {
        Rule rule = new Rule("rule", INSPECTOR, Map.of("a", Severity.MAJOR), Map.of());

        List<RatedIssue> rated = RatedIssue.rateDraft(
                List.of(rule), List.of(issue("rule", "a"), issue("rule", "disabled"), issue("gone", "a")));

        assertEquals(List.of("a"), rated.stream().map(r -> r.issue().checkId()).toList());
    }

    @Test
    void marksTheIssuesOfARuleThatFailedInTheLatestAuditOfTheirOrigin() {
        Rule kept = new Rule("kept", INSPECTOR, Map.of("a", Severity.MAJOR), Map.of());
        Rule fresh = new Rule("fresh", INSPECTOR, Map.of("a", Severity.MAJOR), Map.of());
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
                rated.stream().map(RatedIssue::ruleFailed).toList());
    }

    @Test
    void aSiteThatARuleNewlyExcludesReadsNoneOfItsStoredIssues() {
        Rule rule = new Rule("rule", INSPECTOR, Map.of("a", Severity.MAJOR), Map.of());
        List<StoredAudit> audits =
                List.of(new StoredAudit(stamp(Origin.SERVER, "2026-12-08T10:00:00Z"), List.of(issue("rule", "a"))));

        assertEquals(
                1,
                RatedIssue.rate(rulesOf("luxe", List.of("digitall"), rule), audits)
                        .size());
        assertEquals(List.of(), RatedIssue.rate(rulesOf("luxe", List.of("digitall", "luxe"), rule), audits));
    }

    private static List<Rule> rulesOf(String siteKey, List<String> excludedSites, Rule rule) {
        return RuleLoader.appliesTo(RuleLoader.SYSTEM_SITE, excludedSites, siteKey) ? List.of(rule) : List.of();
    }

    private static Stamp stamp(Origin origin, String at) {
        return new Stamp("site", "page", "en", origin, "alice", origin + at, Instant.parse(at));
    }
}
