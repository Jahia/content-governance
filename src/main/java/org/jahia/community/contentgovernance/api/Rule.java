package org.jahia.community.contentgovernance.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A rule and its enabled checks. {@code domain} holds the folders from the domain root of its site to the rule, such
 * as {@code [seo]}, and is empty for a rule outside any domain. {@code lastModified} is the {@code jcr:lastModified}
 * of its node, null when unknown.
 */
public record Rule(String uuid, Inspector inspector, Map<String, Severity> checks, List<String> sites,
        Map<String, List<String>> properties, List<String> domain, Instant lastModified) {

    public Rule {
        Objects.requireNonNull(uuid);
        Objects.requireNonNull(inspector);
        checks = Map.copyOf(checks);
        sites = List.copyOf(sites);
        properties = Map.copyOf(properties);
        domain = List.copyOf(domain);
    }

    public Rule(String uuid, Inspector inspector, Map<String, Severity> checks, List<String> sites,
            Map<String, List<String>> properties) {
        this(uuid, inspector, checks, sites, properties, List.of(), null);
    }

    public boolean appliesTo(String siteKey) {
        return sites.isEmpty() || sites.contains(siteKey);
    }

    public Severity severity(String checkId) {
        return checks.get(checkId);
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
