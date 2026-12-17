package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLName;
import org.jahia.community.contentgovernance.api.Scope;

@GraphQLName("ContentGovernanceScope")
@GraphQLDescription("What a group checks, which its type tells")
public enum GqlScope {
    @GraphQLDescription("A page or another main resource: a contentgovernance:pageCheckGroup, in a domain")
    MAIN_RESOURCE(Scope.MAIN_RESOURCE),
    @GraphQLDescription("The site: a contentgovernance:siteCheckGroup, in contents/content-governance/site-level")
    SITE(Scope.SITE);

    private final Scope scope;

    GqlScope(Scope scope) {
        this.scope = scope;
    }

    Scope scope() {
        return scope;
    }

    static GqlScope of(Scope scope) {
        return scope == Scope.SITE ? SITE : MAIN_RESOURCE;
    }
}
