package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.api.Severity;

@GraphQLName("ContentGovernanceCheck")
public class GqlCheck {

    private final String id;
    private final Severity severity;

    GqlCheck(String id, Severity severity) {
        this.id = id;
        this.severity = severity;
    }

    @GraphQLField
    @GraphQLName("id")
    @GraphQLNonNull
    public String getId() {
        return id;
    }

    @GraphQLField
    @GraphQLName("severity")
    @GraphQLNonNull
    public String getSeverity() {
        return severity.name();
    }
}
