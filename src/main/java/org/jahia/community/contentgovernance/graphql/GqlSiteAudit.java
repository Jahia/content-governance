package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.core.AuditOutcome;

import java.util.List;

@GraphQLName("ContentGovernanceSiteAudit")
public class GqlSiteAudit {

    private final AuditOutcome outcome;

    GqlSiteAudit(AuditOutcome outcome) {
        this.outcome = outcome;
    }

    @GraphQLField
    @GraphQLName("auditId")
    @GraphQLNonNull
    public String getAuditId() {
        return outcome.audit().stamp().auditId();
    }

    @GraphQLField
    @GraphQLName("issues")
    @GraphQLNonNull
    public List<GqlIssue> getIssues() {
        return GqlIssue.of(outcome);
    }

    @GraphQLField
    @GraphQLName("failedRuleUuids")
    @GraphQLNonNull
    @GraphQLDescription("The site rules that could not run: their stored issues stay, and may be outdated")
    public List<String> getFailedRuleUuids() {
        return outcome.audit().failedRuleUuids().stream().sorted().toList();
    }
}
