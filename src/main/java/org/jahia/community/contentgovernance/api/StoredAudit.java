package org.jahia.community.contentgovernance.api;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public record StoredAudit(Stamp stamp, List<Issue> issues, Set<String> failedRuleUuids) {
    public StoredAudit {
        Objects.requireNonNull(stamp);
        issues = List.copyOf(issues);
        failedRuleUuids = Set.copyOf(failedRuleUuids);
    }

    public StoredAudit(Stamp stamp, List<Issue> issues) {
        this(stamp, issues, Set.of());
    }
}
