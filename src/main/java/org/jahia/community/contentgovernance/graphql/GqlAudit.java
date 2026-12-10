package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;

import java.util.List;

@GraphQLName("ContentGovernanceAudit")
@GraphQLDescription("The latest stored audit of a main resource from one origin, one with no issue included")
public class GqlAudit {

    private final StoredAudit audit;
    private final Stamp stamp;

    GqlAudit(StoredAudit audit) {
        this.audit = audit;
        this.stamp = audit.stamp();
    }

    @GraphQLField
    @GraphQLName("origin")
    @GraphQLNonNull
    public String getOrigin() {
        return stamp.origin().name();
    }

    @GraphQLField
    @GraphQLName("user")
    @GraphQLNonNull
    public String getUser() {
        return stamp.user();
    }

    @GraphQLField
    @GraphQLName("auditId")
    @GraphQLNonNull
    public String getAuditId() {
        return stamp.auditId();
    }

    @GraphQLField
    @GraphQLName("timestamp")
    @GraphQLNonNull
    @GraphQLDescription("When the audit started")
    public String getTimestamp() {
        return stamp.timestamp().toString();
    }

    @GraphQLField
    @GraphQLName("failedRuleUuids")
    @GraphQLNonNull
    @GraphQLDescription("The rules that could not run in this audit: their stored issues come from an older audit")
    public List<String> getFailedRuleUuids() {
        return audit.failedRuleUuids().stream().sorted().toList();
    }
}
