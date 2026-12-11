package org.jahia.community.contentgovernance.store;

import java.time.Instant;
import javax.persistence.Column;
import javax.persistence.Embeddable;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Stamp;

@Embeddable
class StampColumns {
    @Column(name = "site_key", nullable = false)
    String siteKey;

    @Column(name = "main_resource_uuid", nullable = false, length = 36)
    String mainResourceUuid;

    @Column(name = "lang", nullable = false, length = 32)
    String language;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", nullable = false, length = 16)
    Origin origin;

    @Column(name = "user_name", nullable = false)
    String userName;

    @Column(name = "audit_id", nullable = false, length = 64)
    String auditId;

    @Column(name = "started_at", nullable = false)
    Instant startedAt;

    static StampColumns of(Stamp stamp) {
        StampColumns columns = new StampColumns();
        columns.siteKey = stamp.siteKey();
        columns.mainResourceUuid = stamp.mainResourceUuid();
        columns.language = stamp.language();
        columns.origin = stamp.origin();
        columns.userName = stamp.user();
        columns.auditId = stamp.auditId();
        columns.startedAt = stamp.timestamp();
        return columns;
    }

    Stamp toStamp() {
        return new Stamp(siteKey, mainResourceUuid, language, origin, userName, auditId, startedAt);
    }
}
