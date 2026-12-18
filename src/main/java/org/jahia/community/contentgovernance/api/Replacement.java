package org.jahia.community.contentgovernance.api;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public record Replacement(Stamp stamp, Set<String> groupUuids, Set<String> failedGroupUuids, List<Issue> issues) {
    public Replacement {
        Objects.requireNonNull(stamp);
        groupUuids = Set.copyOf(groupUuids);
        failedGroupUuids = Set.copyOf(failedGroupUuids);
        issues = List.copyOf(issues);
        for (String failed : failedGroupUuids) {
            if (groupUuids.contains(failed)) {
                throw new IllegalArgumentException("CheckGroup " + failed + " both ran and failed");
            }
        }
        for (Issue issue : issues) {
            if (!groupUuids.contains(issue.groupUuid())) {
                throw new IllegalArgumentException(
                        "Issue of group " + issue.groupUuid() + " outside the replaced groups");
            }
        }
    }
}
