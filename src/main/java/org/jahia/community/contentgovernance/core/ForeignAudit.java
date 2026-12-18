package org.jahia.community.contentgovernance.core;

import java.time.Instant;
import java.util.Set;

public record ForeignAudit(
        String id,
        String token,
        String user,
        String siteKey,
        String mainResourceUuid,
        String language,
        String version,
        Set<String> groupUuids,
        Instant startedAt,
        Instant expiresAt) {}
