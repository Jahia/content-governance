package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLName;
import org.jahia.community.contentgovernance.api.Origin;

@GraphQLName("ContentGovernanceOrigin")
@GraphQLDescription("Which half of a main resource audit ran the groups of an audit")
public enum GqlOrigin {
    @GraphQLDescription("The server groups, which content governance runs on the Jahia server")
    SERVER(Origin.SERVER),
    @GraphQLDescription("The foreign groups, which the browser runs on the rendered page and submits")
    FOREIGN(Origin.FOREIGN);

    private final Origin origin;

    GqlOrigin(Origin origin) {
        this.origin = origin;
    }

    Origin origin() {
        return origin;
    }

    static GqlOrigin of(Origin origin) {
        return origin == Origin.SERVER ? SERVER : FOREIGN;
    }
}
