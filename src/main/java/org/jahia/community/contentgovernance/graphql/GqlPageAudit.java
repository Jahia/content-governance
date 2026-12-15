package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.core.PageAuditReport;

@GraphQLName("ContentGovernancePageAudit")
@GraphQLDescription(
        "A main resource audit that started: the server groups run in the background, and the foreign groups"
                + " run in the browser; read mainResource.auditState with this auditId until it is no longer RUNNING")
public class GqlPageAudit {

    private final PageAuditReport report;

    GqlPageAudit(PageAuditReport report) {
        this.report = report;
    }

    @GraphQLField
    @GraphQLName("auditId")
    @GraphQLNonNull
    @GraphQLDescription("The audit id of both halves, server and foreign")
    public String getAuditId() {
        return report.foreignAudit().id();
    }

    @GraphQLField
    @GraphQLName("foreignAudit")
    @GraphQLNonNull
    public GqlForeignAudit getForeignAudit() {
        return new GqlForeignAudit(report.foreignAudit(), report.foreignGroups());
    }
}
