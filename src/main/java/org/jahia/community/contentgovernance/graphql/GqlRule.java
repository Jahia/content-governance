package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.api.Rule;

import java.util.List;
import java.util.Map;

@GraphQLName("ContentGovernanceRule")
public class GqlRule {

    private final Rule rule;

    GqlRule(Rule rule) {
        this.rule = rule;
    }

    @GraphQLField
    @GraphQLName("uuid")
    @GraphQLNonNull
    public String getUuid() {
        return rule.uuid();
    }

    @GraphQLField
    @GraphQLName("nodeType")
    @GraphQLNonNull
    public String getNodeType() {
        return rule.inspector().ruleNodeType();
    }

    @GraphQLField
    @GraphQLName("scope")
    @GraphQLNonNull
    public String getScope() {
        return rule.inspector().scope().name();
    }

    @GraphQLField
    @GraphQLName("checks")
    @GraphQLNonNull
    @GraphQLDescription("The enabled checks of the rule, ordered by id")
    public List<GqlCheck> getChecks() {
        return rule.checks().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> new GqlCheck(e.getKey(), e.getValue())).toList();
    }

    @GraphQLField
    @GraphQLName("properties")
    @GraphQLNonNull
    public List<GqlEntry> getProperties() {
        return rule.properties().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> new GqlEntry(e.getKey(), String.join(",", e.getValue()))).toList();
    }
}
