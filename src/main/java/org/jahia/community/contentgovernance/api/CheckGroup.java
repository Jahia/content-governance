package org.jahia.community.contentgovernance.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A group of checks, with the checks that it enables. {@code domain} holds the folders from the domain root of its site
 * to the group, such as {@code [seo]}, and is empty for a group outside any domain. {@code lastModified} is the
 * {@code jcr:lastModified} of its node, null when unknown.
 */
public record CheckGroup(
        String uuid,
        String nodeType,
        Inspector inspector,
        Map<String, Check> checks,
        Map<String, List<String>> properties,
        List<String> domain,
        Instant lastModified) {

    public static final String VALUE = "value";

    public CheckGroup {
        Objects.requireNonNull(uuid);
        Objects.requireNonNull(nodeType);
        Objects.requireNonNull(inspector);
        checks = Map.copyOf(checks);
        properties = Map.copyOf(properties);
        domain = List.copyOf(domain);
    }

    /** The severity of an issue of the check now, null when it is hidden or the check is not enabled. */
    public Severity severity(String checkId, Map<String, String> data) {
        Check check = checks.get(checkId);
        return check == null ? null : check.rate(data);
    }

    /** The threshold that an audit reports against, null for a check that is not graded. */
    public Long threshold(String checkId) {
        return checks.get(checkId) instanceof Check.Graded graded ? graded.threshold() : null;
    }

    public boolean isEnabled(String checkId) {
        return checks.containsKey(checkId);
    }

    public List<String> values(String name) {
        return properties.getOrDefault(name, List.of());
    }

    public String property(String name) {
        List<String> values = values(name);
        return values.isEmpty() ? null : values.get(0);
    }
}
