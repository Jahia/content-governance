package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.core.PageAuditReport;

@GraphQLName("ContentGovernancePageAudit")
@GraphQLDescription("A main resource audit that started: the server rules run in the background, and the foreign rules"
        + " run in the browser; read mainResource until its audits list this auditId for the server and, when there"
        + " are foreign rules, for the foreign origin")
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
        return new GqlForeignAudit(report.foreignAudit(), report.foreignRules());
    }
}
