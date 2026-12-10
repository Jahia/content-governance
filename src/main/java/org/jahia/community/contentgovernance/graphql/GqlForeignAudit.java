package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.core.ForeignAudit;

import java.util.List;

@GraphQLName("ContentGovernanceForeignAudit")
public class GqlForeignAudit {

    private final ForeignAudit foreignAudit;
    private final List<Rule> rules;

    GqlForeignAudit(ForeignAudit foreignAudit, List<Rule> rules) {
        this.foreignAudit = foreignAudit;
        this.rules = rules;
    }

    @GraphQLField
    @GraphQLName("id")
    @GraphQLNonNull
    public String getId() {
        return foreignAudit.id();
    }

    @GraphQLField
    @GraphQLName("token")
    @GraphQLNonNull
    public String getToken() {
        return foreignAudit.token();
    }

    @GraphQLField
    @GraphQLName("mainResourceUuid")
    @GraphQLNonNull
    public String getMainResourceUuid() {
        return foreignAudit.mainResourceUuid();
    }

    @GraphQLField
    @GraphQLName("version")
    @GraphQLNonNull
    public String getVersion() {
        return foreignAudit.version();
    }

    @GraphQLField
    @GraphQLName("startedAt")
    @GraphQLNonNull
    public String getStartedAt() {
        return foreignAudit.startedAt().toString();
    }

    @GraphQLField
    @GraphQLName("expiresAt")
    @GraphQLNonNull
    public String getExpiresAt() {
        return foreignAudit.expiresAt().toString();
    }

    @GraphQLField
    @GraphQLName("rules")
    @GraphQLNonNull
    public List<GqlRule> getRules() {
        return rules.stream().map(GqlRule::new).toList();
    }
}
