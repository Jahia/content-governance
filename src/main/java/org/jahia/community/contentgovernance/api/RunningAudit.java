package org.jahia.community.contentgovernance.api;

import java.time.Instant;
import java.util.Objects;

public record RunningAudit(Stamp stamp, Instant expiresAt) {
    public RunningAudit {
        Objects.requireNonNull(stamp);
        Objects.requireNonNull(expiresAt);
    }
}
