package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.List;

@GraphQLName("ContentGovernancePropertyInput")
public class GqlPropertyInput {

    private final String name;
    private final List<String> values;

    public GqlPropertyInput(
            @GraphQLName("name") @GraphQLNonNull String name,
            @GraphQLName("values") @GraphQLNonNull List<String> values) {
        this.name = name;
        this.values = values;
    }

    @GraphQLField
    @GraphQLName("name")
    @GraphQLNonNull
    public String getName() {
        return name;
    }

    @GraphQLField
    @GraphQLName("values")
    @GraphQLNonNull
    public List<String> getValues() {
        return values;
    }
}
