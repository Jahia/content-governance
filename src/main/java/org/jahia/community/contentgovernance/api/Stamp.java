package org.jahia.community.contentgovernance.api;

import java.time.Instant;
import java.util.Objects;

public record Stamp(
        String siteKey,
        String mainResourceUuid,
        String language,
        Origin origin,
        String user,
        String auditId,
        Instant timestamp) {

    public Stamp {
        Objects.requireNonNull(siteKey);
        Objects.requireNonNull(mainResourceUuid);
        Objects.requireNonNull(language);
        Objects.requireNonNull(origin);
        Objects.requireNonNull(user);
        Objects.requireNonNull(auditId);
        Objects.requireNonNull(timestamp);
    }
}
