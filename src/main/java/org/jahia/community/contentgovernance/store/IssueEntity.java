package org.jahia.community.contentgovernance.store;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import org.hibernate.annotations.Type;

@Entity
@Table(name = "jahia_content_governance_issue")
class IssueEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    long id;

    @Column(name = "audit_row_id", nullable = false)
    long auditRowId;

    @Column(name = "main_resource_uuid", nullable = false, length = 36)
    String mainResourceUuid;

    @Column(name = "lang", nullable = false, length = 32)
    String language;

    @Column(name = "group_uuid", nullable = false, length = 36)
    String groupUuid;

    @Column(name = "check_id", nullable = false)
    String checkId;

    @Column(name = "node_uuid")
    String nodeUuid;

    @Column(name = "target_property")
    String property;

    @Column(name = "target_lang", length = 32)
    String targetLanguage;

    @Type(type = "text")
    @Column(name = "target_extra", nullable = false)
    String targetExtra;

    @Type(type = "text")
    @Column(name = "issue_data", nullable = false)
    String data;

    @Column(name = "measure_value")
    Long measureValue;
}
