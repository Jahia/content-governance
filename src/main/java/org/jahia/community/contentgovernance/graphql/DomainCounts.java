package org.jahia.community.contentgovernance.graphql;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jahia.community.contentgovernance.api.IssueCount;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Severity;

/** The issues that {@link RatedIssue} drops count nowhere: of a disabled check, of a rule that is gone, or hidden. */
final class DomainCounts {

    static final String NO_DOMAIN = "";

    private final Map<String, Rule> rules;
    private final Map<String, long[]> byDomain = new TreeMap<>();

    DomainCounts(Map<String, Rule> rules) {
        this.rules = rules;
    }

    static Map<String, Rule> byUuid(Collection<Rule> rules) {
        Map<String, Rule> byUuid = new TreeMap<>();
        rules.forEach(rule -> byUuid.put(rule.uuid(), rule));
        return byUuid;
    }

    static String domainOf(Rule rule) {
        return rule.domain().isEmpty() ? NO_DOMAIN : rule.domain().get(0);
    }

    void add(String ruleUuid, String checkId, Map<String, String> data, long count) {
        Rule rule = rules.get(ruleUuid);
        add(rule, rule == null ? null : rule.severity(checkId, data), count);
    }

    /** Takes the band of a graded check, and the severity of a fixed check from the rule. */
    void add(IssueCount count) {
        Rule rule = rules.get(count.ruleUuid());
        if (rule != null && rule.isEnabled(count.checkId())) {
            add(rule, count.band() != null ? count.band() : rule.severity(count.checkId(), Map.of()), count.count());
        }
    }

    private void add(Rule rule, Severity severity, long count) {
        if (severity != null) {
            byDomain.computeIfAbsent(domainOf(rule), domain -> new long[2])[severity == Severity.MAJOR ? 0 : 1] +=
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
