package org.jahia.community.contentgovernance.core;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Target;

final class ForeignRunner {

    static final Duration LIFETIME = Duration.ofMinutes(15);
    static final int MAX_ISSUES = 1000;
    static final int MAX_PROPERTY = 255;
    static final int MAX_LANGUAGE = 32;
    static final int MAX_ENTRIES = 32;
    static final int MAX_KEY = 255;
    static final int MAX_VALUE = 8192;
    private static final Pattern NODE_UUID =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private final Map<String, ForeignAudit> audits = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    ForeignRunner(Clock clock) {
        this.clock = clock;
    }

    ForeignAudit open(
            String user,
            String siteKey,
            String mainResourceUuid,
            String language,
            String version,
            Collection<Rule> rules) {
        Instant now = clock.instant();
        audits.values().removeIf(audit -> audit.expiresAt().isBefore(now));
        byte[] token = new byte[32];
        random.nextBytes(token);
        ForeignAudit audit = new ForeignAudit(
                UUID.randomUUID().toString(),
                Base64.getUrlEncoder().withoutPadding().encodeToString(token),
                user,
                siteKey,
                mainResourceUuid,
                language,
                version,
                rules.stream().map(Rule::uuid).collect(Collectors.toUnmodifiableSet()),
                now,
                now.plus(LIFETIME));
        audits.put(audit.id(), audit);
        return audit;
    }

    ForeignAudit authenticate(String auditId, String token, String user) {
        ForeignAudit audit = auditId == null ? null : audits.get(auditId);
        if (audit == null) {
            throw new ForeignAuditRejectedException("Unknown or closed foreign audit");
        }
        if (token == null || !MessageDigest.isEqual(audit.token().getBytes(UTF_8), token.getBytes(UTF_8))) {
            throw new ForeignAuditRejectedException("Wrong token");
        }
        if (!audit.user().equals(user)) {
            throw new ForeignAuditRejectedException("The foreign audit belongs to another user");
        }
        return audit;
    }

    List<Issue> accept(
            String auditId,
            String token,
            String user,
            String version,
            List<Issue> issues,
            Set<String> ranRuleUuids,
            Set<String> failedRuleUuids,
            Collection<Rule> rules) {
        ForeignAudit audit = authenticate(auditId, token, user);
        if (clock.instant().isAfter(audit.expiresAt())) {
            audits.remove(auditId);
            throw new ForeignAuditRejectedException("The foreign audit expired");
        }
        if (!audit.version().equals(version)) {
            throw new ForeignAuditRejectedException("The content changed since the foreign audit opened");
        }
        if (issues.size() > MAX_ISSUES) {
            throw new ForeignAuditRejectedException("More than " + MAX_ISSUES + " issues");
        }
        for (String reported : union(ranRuleUuids, failedRuleUuids)) {
            if (!audit.ruleUuids().contains(reported)) {
                throw new ForeignAuditRejectedException("The foreign audit does not expect rule " + reported);
            }
            if (ranRuleUuids.contains(reported) && failedRuleUuids.contains(reported)) {
                throw new ForeignAuditRejectedException("Rule " + reported + " both ran and failed");
            }
        }
        for (String expected : audit.ruleUuids()) {
            if (!ranRuleUuids.contains(expected) && !failedRuleUuids.contains(expected)) {
                throw new ForeignAuditRejectedException(
                        "Rule " + expected + " is reported neither as ran nor as failed");
            }
        }
        Map<String, Rule> current = new HashMap<>();
        rules.forEach(rule -> current.put(rule.uuid(), rule));
        List<Issue> accepted = new ArrayList<>();
        for (Issue issue : issues) {
            checkBounds(issue);
            if (!audit.ruleUuids().contains(issue.ruleUuid())) {
                throw new ForeignAuditRejectedException("The foreign audit does not expect rule " + issue.ruleUuid());
            }
            if (!ranRuleUuids.contains(issue.ruleUuid())) {
                throw new ForeignAuditRejectedException("Rule " + issue.ruleUuid() + " failed and has issues");
            }
            Rule rule = current.get(issue.ruleUuid());
            if (rule == null) {
                throw new ForeignAuditRejectedException("Rule " + issue.ruleUuid() + " no longer exists");
            }
            if (!rule.isEnabled(issue.checkId())) {
                throw new ForeignAuditRejectedException(
                        "Check " + issue.checkId() + " of rule " + rule.uuid() + " is not enabled");
            }
            if (!(rule.inspector() instanceof ForeignInspector inspector)) {
                throw new ForeignAuditRejectedException("No foreign inspector for rule " + rule.uuid());
            }
            try {
                inspector.validate(rule, issue);
            } catch (IllegalArgumentException e) {
                throw new ForeignAuditRejectedException(
                        "Malformed issue of rule " + rule.uuid() + ": " + e.getMessage());
            }
            accepted.add(issue);
        }
        if (!audits.remove(auditId, audit)) {
            throw new ForeignAuditRejectedException("Unknown or closed foreign audit");
        }
        return accepted;
    }

    void reopen(ForeignAudit audit) {
        audits.putIfAbsent(audit.id(), audit);
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> all = new HashSet<>(a);
        all.addAll(b);
        return all;
    }

    private static void checkBounds(Issue issue) {
        Target target = issue.target();
        if (target.nodeUuid() == null || !NODE_UUID.matcher(target.nodeUuid()).matches()) {
            throw new ForeignAuditRejectedException("The node uuid of an issue is not a UUID");
        }
        if (!fits(issue.checkId(), MAX_KEY)
                || !fits(target.property(), MAX_PROPERTY)
                || !fits(target.language(), MAX_LANGUAGE)
                || !fits(target.extra())
                || !fits(issue.data())) {
            throw new ForeignAuditRejectedException("An issue of rule " + issue.ruleUuid() + " is too long: at most "
                    + MAX_KEY + " characters of check, " + MAX_PROPERTY + " of property, " + MAX_LANGUAGE
                    + " of language, and " + MAX_ENTRIES + " locator or data entries with keys of " + MAX_KEY
                    + " and values of " + MAX_VALUE);
        }
    }

    private static boolean fits(String value, int max) {
        return value == null || value.length() <= max;
    }

    private static boolean fits(Map<String, String> map) {
        return map.size() <= MAX_ENTRIES
                && map.entrySet().stream().allMatch(e -> fits(e.getKey(), MAX_KEY) && fits(e.getValue(), MAX_VALUE));
    }
}
