package org.jahia.community.contentgovernance.api;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * {@code domain} is the node name of the domain of a page group, null for a site group; {@code lastModified} is null
 * when unknown.
 */
public record CheckGroup(
        String uuid,
        String nodeType,
        Inspector inspector,
        Scope scope,
        Map<String, Check> checks,
        Map<String, List<String>> properties,
        String domain,
        Instant lastModified) {

    public static final String VALUE = "value";
    public static final String THRESHOLD = "threshold";

    public CheckGroup {
        Objects.requireNonNull(uuid);
        Objects.requireNonNull(nodeType);
        Objects.requireNonNull(inspector);
        Objects.requireNonNull(scope);
        if ((scope == Scope.SITE) != (domain == null)) {
            throw new IllegalArgumentException("A page group has a domain, a site group has none: " + uuid);
        }
        checks = Map.copyOf(checks);
        properties = Map.copyOf(properties);
    }

    /** Null when the issue is hidden or the check is not enabled. */
    public Severity severity(String checkId, Map<String, String> data) {
        Check check = checks.get(checkId);
        return check == null ? null : check.rate(data);
    }

    /** Null for a check that is not graded. */
    public Long threshold(String checkId) {
        return checks.get(checkId) instanceof Check.Graded graded ? graded.threshold() : null;
    }

    /** Past the stricter threshold of a graded check. */
    public boolean reports(String checkId, long value) {
        return checks.get(checkId) instanceof Check.Graded graded
                && graded.direction().isPast(value, graded.threshold());
    }

    /** A graded check fills {@link #THRESHOLD} with the threshold that the issue passes now. */
    public String message(Issue issue, Locale locale) {
        Severity severity = severity(issue.checkId(), issue.data());
        if (!(checks.get(issue.checkId()) instanceof Check.Graded graded) || severity == null) {
            return inspector.messages().message(issue, locale);
        }
        Map<String, String> data = new HashMap<>(issue.data());
        data.put(THRESHOLD, String.valueOf(severity == Severity.MAJOR ? graded.major() : graded.minor()));
        return inspector
                .messages()
                .message(new Issue(issue.groupUuid(), issue.checkId(), issue.target(), data), locale);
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
