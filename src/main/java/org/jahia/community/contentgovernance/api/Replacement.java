package org.jahia.community.contentgovernance.api;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public record Replacement(Stamp stamp, Set<String> ruleUuids, Set<String> failedRuleUuids, List<Issue> issues) {
    public Replacement {
        Objects.requireNonNull(stamp);
        ruleUuids = Set.copyOf(ruleUuids);
        failedRuleUuids = Set.copyOf(failedRuleUuids);
        issues = List.copyOf(issues);
        for (String failed : failedRuleUuids) {
            if (ruleUuids.contains(failed)) {
                throw new IllegalArgumentException("Rule " + failed + " both ran and failed");
            }
        }
        for (Issue issue : issues) {
            if (!ruleUuids.contains(issue.ruleUuid())) {
                throw new IllegalArgumentException("Issue of rule " + issue.ruleUuid() + " outside the replaced rules");
            }
        }
    }
}
