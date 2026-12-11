package org.jahia.community.contentgovernance.store;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;

/** A main resource in a language that the store holds data for: a writer locks this row. */
@Entity
@Table(name = "jahia_content_governance_resource")
class ResourceEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    long id;

    @Column(name = "main_resource_uuid", nullable = false, length = 36)
    String mainResourceUuid;

    @Column(name = "lang", nullable = false, length = 32)
    String language;
}
