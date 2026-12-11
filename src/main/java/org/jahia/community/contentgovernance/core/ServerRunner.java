package org.jahia.community.contentgovernance.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Replacement;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;
import org.jahia.community.contentgovernance.api.Subject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class ServerRunner {

    private static final Logger logger = LoggerFactory.getLogger(ServerRunner.class);

    record Run(List<Issue> issues, Set<String> ruleUuids, Set<String> failedRuleUuids) {
        Replacement replacement(Stamp stamp) {
            return new Replacement(stamp, ruleUuids, failedRuleUuids, issues);
        }

        AuditOutcome outcome(List<Rule> rules, Stamp stamp) {
            return new AuditOutcome(rules, new StoredAudit(stamp, issues, failedRuleUuids));
        }

        DraftIssues draft(List<Rule> rules, String nodeUuid) {
            return new DraftIssues(
                    rules,
                    issues.stream()
                            .filter(issue -> Objects.equals(issue.target().nodeUuid(), nodeUuid))
                            .toList());
        }
    }

    private ServerRunner() {}

    static Run run(Collection<Rule> rules, List<Subject> subjects) {
        Map<ServerInspector, List<Rule>> byInspector = new LinkedHashMap<>();
        for (Rule rule : rules) {
            if (rule.inspector() instanceof ServerInspector inspector) {
                byInspector.computeIfAbsent(inspector, i -> new ArrayList<>()).add(rule);
            }
        }
        List<Issue> issues = new ArrayList<>();
        Set<String> ran = new HashSet<>();
        Set<String> failed = new HashSet<>();
        byInspector.forEach((inspector, batch) -> {
            List<String> uuids = batch.stream().map(Rule::uuid).toList();
            try {
                issues.addAll(enabled(batch, inspector.inspect(batch, subjects)));
                ran.addAll(uuids);
            } catch (RuntimeException e) {
                logger.warn("{} failed on {} subjects", inspector.getClass().getName(), subjects.size(), e);
                failed.addAll(uuids);
            }
        });
        return new Run(issues, ran, failed);
    }

    private static List<Issue> enabled(List<Rule> batch, List<Issue> issues) {
        Map<String, Rule> byUuid = new HashMap<>();
        batch.forEach(rule -> byUuid.put(rule.uuid(), rule));
        return issues.stream()
                .filter(issue -> {
                    Rule rule = byUuid.get(issue.ruleUuid());
                    return rule != null && rule.isEnabled(issue.checkId());
                })
                .toList();
    }
}
