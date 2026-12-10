package org.jahia.community.contentgovernance.store;

import org.hibernate.annotations.Type;

import javax.persistence.Column;
import javax.persistence.Embedded;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;

/** The stamp of a stored audit. */
@Entity
@Table(name = "jahia_content_governance_audit")
class AuditEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    long id;
    @Embedded
    StampColumns stamp;
    @Type(type = "text")
    @Column(name = "failed_rules", nullable = false)
    String failedRules;
}
