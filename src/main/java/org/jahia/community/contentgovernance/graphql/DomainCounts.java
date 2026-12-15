package org.jahia.community.contentgovernance.graphql;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.IssueCount;
import org.jahia.community.contentgovernance.api.Severity;

/** The issues that {@link RatedIssue} drops count nowhere: of a disabled check, of a group that is gone, or hidden. */
final class DomainCounts {

    static final String NO_DOMAIN = "";

    private final Map<String, CheckGroup> groups;
    private final Map<String, long[]> byDomain = new TreeMap<>();

    DomainCounts(Map<String, CheckGroup> groups) {
        this.groups = groups;
    }

    static Map<String, CheckGroup> byUuid(Collection<CheckGroup> groups) {
        Map<String, CheckGroup> byUuid = new TreeMap<>();
        groups.forEach(group -> byUuid.put(group.uuid(), group));
        return byUuid;
    }

    static String domainOf(CheckGroup group) {
        return group.domain().isEmpty() ? NO_DOMAIN : group.domain().get(0);
    }

    void add(String groupUuid, String checkId, Map<String, String> data, long count) {
        CheckGroup group = groups.get(groupUuid);
        add(group, group == null ? null : group.severity(checkId, data), count);
    }

    /** Takes the band of a graded check, and the severity of a fixed check from the group. */
    void add(IssueCount count) {
        CheckGroup group = groups.get(count.groupUuid());
        if (group != null && group.isEnabled(count.checkId())) {
            add(group, count.band() != null ? count.band() : group.severity(count.checkId(), Map.of()), count.count());
        }
    }

    private void add(CheckGroup group, Severity severity, long count) {
        if (severity != null) {
            byDomain.computeIfAbsent(domainOf(group), domain -> new long[2])[severity == Severity.MAJOR ? 0 : 1] +=
                    count;
        }
    }

    /** The counts of every domain when {@code domain} is null. */
    long major(String domain) {
        return sum(domain, 0);
    }

    long minor(String domain) {
        return sum(domain, 1);
    }

    private long sum(String domain, int severity) {
        if (domain != null) {
            long[] counts = byDomain.get(domain);
            return counts == null ? 0 : counts[severity];
        }
        return byDomain.values().stream().mapToLong(counts -> counts[severity]).sum();
    }

    List<GqlCounts> toGql() {
        return byDomain.entrySet().stream()
                .map(entry -> new GqlCounts(entry.getKey(), entry.getValue()[0], entry.getValue()[1]))
                .toList();
    }
}
