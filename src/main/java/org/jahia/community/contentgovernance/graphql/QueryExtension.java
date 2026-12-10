package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import graphql.annotations.annotationTypes.GraphQLTypeExtension;
import org.jahia.modules.graphql.provider.dxm.DXGraphQLProvider;

@GraphQLTypeExtension(DXGraphQLProvider.Query.class)
public final class QueryExtension {

    private QueryExtension() {
    }

    @GraphQLField
    @GraphQLName("contentGovernance")
    @GraphQLNonNull
    public static GqlQuery contentGovernance() {
        return new GqlQuery();
    }
}
