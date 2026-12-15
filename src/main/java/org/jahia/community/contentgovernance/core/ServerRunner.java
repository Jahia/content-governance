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
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Replacement;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;
import org.jahia.community.contentgovernance.api.Subject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class ServerRunner {

    private static final Logger logger = LoggerFactory.getLogger(ServerRunner.class);

    record Run(List<Issue> issues, Set<String> groupUuids, Set<String> failedGroupUuids) {
        Replacement replacement(Stamp stamp) {
            return new Replacement(stamp, groupUuids, failedGroupUuids, issues);
        }

        AuditOutcome outcome(List<CheckGroup> groups, Stamp stamp) {
            return new AuditOutcome(groups, new StoredAudit(stamp, issues, failedGroupUuids));
        }

        DraftIssues draft(List<CheckGroup> groups, String nodeUuid) {
            return new DraftIssues(
                    groups,
                    issues.stream()
                            .filter(issue -> Objects.equals(issue.target().nodeUuid(), nodeUuid))
                            .toList());
        }
    }

    private ServerRunner() {}

    static Run run(Collection<CheckGroup> groups, List<Subject> subjects) {
        Map<ServerInspector, List<CheckGroup>> byInspector = new LinkedHashMap<>();
        for (CheckGroup group : groups) {
            if (group.inspector() instanceof ServerInspector inspector) {
                byInspector.computeIfAbsent(inspector, i -> new ArrayList<>()).add(group);
            }
        }
        List<Issue> issues = new ArrayList<>();
        Set<String> ran = new HashSet<>();
        Set<String> failed = new HashSet<>();
        byInspector.forEach((inspector, batch) -> {
            List<String> uuids = batch.stream().map(CheckGroup::uuid).toList();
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

    private static List<Issue> enabled(List<CheckGroup> batch, List<Issue> issues) {
        Map<String, CheckGroup> byUuid = new HashMap<>();
        batch.forEach(group -> byUuid.put(group.uuid(), group));
        return issues.stream()
                .filter(issue -> {
                    CheckGroup group = byUuid.get(issue.groupUuid());
                    return group != null && group.isEnabled(issue.checkId());
                })
                .toList();
    }
}
