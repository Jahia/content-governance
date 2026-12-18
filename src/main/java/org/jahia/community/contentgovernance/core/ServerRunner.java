package org.jahia.community.contentgovernance.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.RenderedPage;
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

        Run failing(Collection<String> uuids) {
            Set<String> failed = new HashSet<>(failedGroupUuids);
            failed.addAll(uuids);
            return new Run(issues, groupUuids, failed);
        }
    }

    private ServerRunner() {}

    static RenderedPage renderedPage(Collection<CheckGroup> groups, Supplier<RenderedPage> render) {
        return pageGroups(groups).isEmpty() ? RenderedPage.NONE : render.get();
    }

    static Run run(Collection<CheckGroup> groups, RenderedPage page, List<Subject> subjects) {
        List<CheckGroup> pageGroups = pageGroups(groups);
        if (page.isRendered() || pageGroups.isEmpty()) {
            return run(groups, subjects);
        }
        List<CheckGroup> others =
                groups.stream().filter(group -> !pageGroups.contains(group)).toList();
        return run(others, subjects)
                .failing(pageGroups.stream().map(CheckGroup::uuid).toList());
    }

    private static List<CheckGroup> pageGroups(Collection<CheckGroup> groups) {
        return groups.stream()
                .filter(group ->
                        group.inspector() instanceof ServerInspector inspector && inspector.readsRenderedPage())
                .toList();
    }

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
