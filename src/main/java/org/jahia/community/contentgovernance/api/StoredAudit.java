package org.jahia.community.contentgovernance.api;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public record StoredAudit(Stamp stamp, List<Issue> issues, Set<String> failedGroupUuids) {
    public StoredAudit {
        Objects.requireNonNull(stamp);
        issues = List.copyOf(issues);
        failedGroupUuids = Set.copyOf(failedGroupUuids);
    }

    public StoredAudit(Stamp stamp, List<Issue> issues) {
        this(stamp, issues, Set.of());
    }
}
