package org.jahia.community.contentgovernance.graphql;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;

record RatedIssue(Stamp stamp, Issue issue, Rule rule, boolean ruleFailed) {

    public Severity severity() {
        return rule.severity(issue.checkId(), issue.data());
    }

    static List<RatedIssue> rateDraft(Collection<Rule> rules, List<Issue> issues) {
        Map<String, Rule> byUuid = byUuid(rules);
        List<RatedIssue> rated = new ArrayList<>();
        issues.forEach(issue -> add(rated, byUuid, null, issue, false));
        return rated;
    }

    static List<RatedIssue> rate(Collection<Rule> rules, List<StoredAudit> audits) {
        Map<String, Rule> byUuid = byUuid(rules);
        Map<String, StoredAudit> latest = new HashMap<>();
        for (StoredAudit audit : audits) {
            latest.merge(
                    keyOf(audit.stamp()),
                    audit,
                    (a, b) -> b.stamp().timestamp().isAfter(a.stamp().timestamp()) ? b : a);
        }
        List<RatedIssue> rated = new ArrayList<>();
        audits.forEach(audit -> {
            Set<String> failed = latest.get(keyOf(audit.stamp())).failedRuleUuids();
            audit.issues()
                    .forEach(issue -> add(rated, byUuid, audit.stamp(), issue, failed.contains(issue.ruleUuid())));
        });
        return rated;
    }

    private static String keyOf(Stamp stamp) {
        return stamp.mainResourceUuid() + "/" + stamp.language() + "/" + stamp.origin();
    }

    private static Map<String, Rule> byUuid(Collection<Rule> rules) {
        Map<String, Rule> byUuid = new HashMap<>();
        rules.forEach(rule -> byUuid.put(rule.uuid(), rule));
        return byUuid;
    }

    private static void add(
            List<RatedIssue> rated, Map<String, Rule> rules, Stamp stamp, Issue issue, boolean ruleFailed) {
        Rule rule = rules.get(issue.ruleUuid());
        if (rule != null && rule.severity(issue.checkId(), issue.data()) != null) {
            rated.add(new RatedIssue(stamp, issue, rule, ruleFailed));
        }
    }
}
