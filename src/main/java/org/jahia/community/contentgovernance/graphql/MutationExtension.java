package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import graphql.annotations.annotationTypes.GraphQLTypeExtension;
import org.jahia.modules.graphql.provider.dxm.DXGraphQLProvider;

@GraphQLTypeExtension(DXGraphQLProvider.Mutation.class)
public final class MutationExtension {

    private MutationExtension() {
    }

    @GraphQLField
    @GraphQLName("contentGovernance")
    @GraphQLNonNull
    public static GqlMutation contentGovernance() {
        return new GqlMutation();
    }
}
