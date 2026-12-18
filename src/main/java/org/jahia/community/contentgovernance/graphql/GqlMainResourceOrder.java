package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLName;

@GraphQLName("ContentGovernanceMainResourceOrder")
@GraphQLDescription("What sorts the rows of the site view, then their path")
public enum GqlMainResourceOrder {
    @GraphQLDescription("The major issues, then the minor issues, of every domain or of one")
    ISSUES,
    @GraphQLDescription("The start of the last audit; a main resource never audited is the oldest")
    LAST_AUDIT
}
