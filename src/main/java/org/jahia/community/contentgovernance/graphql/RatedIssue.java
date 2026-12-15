package org.jahia.community.contentgovernance.graphql;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;

record RatedIssue(Stamp stamp, Issue issue, CheckGroup group, boolean groupFailed) {

    public Severity severity() {
        return group.severity(issue.checkId(), issue.data());
    }

    static List<RatedIssue> rateDraft(Collection<CheckGroup> groups, List<Issue> issues) {
        Map<String, CheckGroup> byUuid = byUuid(groups);
        List<RatedIssue> rated = new ArrayList<>();
        issues.forEach(issue -> add(rated, byUuid, null, issue, false));
        return rated;
    }

    static List<RatedIssue> rate(Collection<CheckGroup> groups, List<StoredAudit> audits) {
        Map<String, CheckGroup> byUuid = byUuid(groups);
        Map<String, StoredAudit> latest = new HashMap<>();
        for (StoredAudit audit : audits) {
            latest.merge(
                    keyOf(audit.stamp()),
                    audit,
                    (a, b) -> b.stamp().timestamp().isAfter(a.stamp().timestamp()) ? b : a);
        }
        List<RatedIssue> rated = new ArrayList<>();
        audits.forEach(audit -> {
            Set<String> failed = latest.get(keyOf(audit.stamp())).failedGroupUuids();
            audit.issues()
                    .forEach(issue -> add(rated, byUuid, audit.stamp(), issue, failed.contains(issue.groupUuid())));
        });
        return rated;
    }

    private static String keyOf(Stamp stamp) {
        return stamp.mainResourceUuid() + "/" + stamp.language() + "/" + stamp.origin();
    }

    private static Map<String, CheckGroup> byUuid(Collection<CheckGroup> groups) {
        Map<String, CheckGroup> byUuid = new HashMap<>();
        groups.forEach(group -> byUuid.put(group.uuid(), group));
        return byUuid;
    }

    private static void add(
            List<RatedIssue> rated, Map<String, CheckGroup> groups, Stamp stamp, Issue issue, boolean groupFailed) {
        CheckGroup group = groups.get(issue.groupUuid());
        if (group != null && group.severity(issue.checkId(), issue.data()) != null) {
            rated.add(new RatedIssue(stamp, issue, group, groupFailed));
        }
    }
}
