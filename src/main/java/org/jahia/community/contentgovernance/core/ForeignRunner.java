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
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Target;

final class ForeignRunner {

    static final Duration LIFETIME = Duration.ofMinutes(15);
    static final int MAX_PROPERTY = 255;
    static final int MAX_LANGUAGE = 32;
    static final int MAX_ENTRIES = 32;
    static final int MAX_KEY = 255;
    static final int MAX_VALUE = 8192;
    static final int MAX_PER_CHECK = 100;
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
            Collection<CheckGroup> groups) {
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
                groups.stream().map(CheckGroup::uuid).collect(Collectors.toUnmodifiableSet()),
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
            Set<String> ranGroupUuids,
            Set<String> failedGroupUuids,
            Collection<CheckGroup> groups) {
        ForeignAudit audit = authenticate(auditId, token, user);
        if (clock.instant().isAfter(audit.expiresAt())) {
            audits.remove(auditId);
            throw new ForeignAuditRejectedException("The foreign audit expired");
        }
        if (!audit.version().equals(version)) {
            throw new ForeignAuditRejectedException("The content changed since the foreign audit opened");
        }
        for (String reported : union(ranGroupUuids, failedGroupUuids)) {
            if (!audit.groupUuids().contains(reported)) {
                throw new ForeignAuditRejectedException("The foreign audit does not expect group " + reported);
            }
            if (ranGroupUuids.contains(reported) && failedGroupUuids.contains(reported)) {
                throw new ForeignAuditRejectedException("CheckGroup " + reported + " both ran and failed");
            }
        }
        for (String expected : audit.groupUuids()) {
            if (!ranGroupUuids.contains(expected) && !failedGroupUuids.contains(expected)) {
                throw new ForeignAuditRejectedException(
                        "CheckGroup " + expected + " is reported neither as ran nor as failed");
            }
        }
        Map<String, CheckGroup> current = new HashMap<>();
        groups.forEach(group -> current.put(group.uuid(), group));
        List<Issue> accepted = new ArrayList<>();
        for (Issue issue : firstIssues(issues)) {
            checkBounds(issue);
            if (!audit.groupUuids().contains(issue.groupUuid())) {
                throw new ForeignAuditRejectedException("The foreign audit does not expect group " + issue.groupUuid());
            }
            if (!ranGroupUuids.contains(issue.groupUuid())) {
                throw new ForeignAuditRejectedException("CheckGroup " + issue.groupUuid() + " failed and has issues");
            }
            CheckGroup group = current.get(issue.groupUuid());
            if (group == null) {
                throw new ForeignAuditRejectedException("CheckGroup " + issue.groupUuid() + " no longer exists");
            }
            if (!group.isEnabled(issue.checkId())) {
                throw new ForeignAuditRejectedException(
                        "Check " + issue.checkId() + " of group " + group.uuid() + " is not enabled");
            }
            if (!(group.inspector() instanceof ForeignInspector inspector)) {
                throw new ForeignAuditRejectedException("No foreign inspector for group " + group.uuid());
            }
            try {
                inspector.validate(group, issue);
            } catch (IllegalArgumentException e) {
                throw new ForeignAuditRejectedException(
                        "Malformed issue of group " + group.uuid() + ": " + e.getMessage());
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

    boolean isOpen(String auditId) {
        return auditId != null && audits.containsKey(auditId);
    }

    private static List<Issue> firstIssues(List<Issue> issues) {
        Map<String, Integer> counts = new HashMap<>();
        return issues.stream()
                .filter(issue ->
                        counts.merge(issue.groupUuid() + "/" + issue.checkId(), 1, Integer::sum) <= MAX_PER_CHECK)
                .toList();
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
            throw new ForeignAuditRejectedException("An issue of group " + issue.groupUuid() + " is too long: at most "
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
