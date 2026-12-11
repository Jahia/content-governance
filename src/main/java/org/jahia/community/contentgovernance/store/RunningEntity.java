package org.jahia.community.contentgovernance.store;

import java.time.Instant;
import javax.persistence.Column;
import javax.persistence.Embedded;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;

@Entity
@Table(name = "jahia_content_governance_running")
class RunningEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    long id;

    @Embedded
    StampColumns stamp;

    @Column(name = "expires_at", nullable = false)
    Instant expiresAt;
}
