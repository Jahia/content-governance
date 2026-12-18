package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.api.RunningAudit;

@GraphQLName("ContentGovernanceRunningAudit")
@GraphQLDescription("An audit of a main resource from one origin that started and has not stored its issues yet")
public class GqlRunningAudit {

    private final RunningAudit audit;

    GqlRunningAudit(RunningAudit audit) {
        this.audit = audit;
    }

    @GraphQLField
    @GraphQLName("origin")
    @GraphQLNonNull
    public GqlOrigin getOrigin() {
        return GqlOrigin.of(audit.stamp().origin());
    }

    @GraphQLField
    @GraphQLName("user")
    @GraphQLNonNull
    public String getUser() {
        return audit.stamp().user();
    }

    @GraphQLField
    @GraphQLName("auditId")
    @GraphQLNonNull
    public String getAuditId() {
        return audit.stamp().auditId();
    }

    @GraphQLField
    @GraphQLName("startedAt")
    @GraphQLNonNull
    public String getStartedAt() {
        return audit.stamp().timestamp().toString();
    }

    @GraphQLField
    @GraphQLName("expiresAt")
    @GraphQLNonNull
    @GraphQLDescription("After this time the audit no longer shows as running, whether it stored its issues or not")
    public String getExpiresAt() {
        return audit.expiresAt().toString();
    }
}
