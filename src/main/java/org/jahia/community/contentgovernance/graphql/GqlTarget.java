package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.contentgovernance.api.Target;

import java.util.List;

@GraphQLName("ContentGovernanceTarget")
public class GqlTarget {

    private final Target target;

    GqlTarget(Target target) {
        this.target = target;
    }

    @GraphQLField
    @GraphQLName("nodeUuid")
    public String getNodeUuid() {
        return target.nodeUuid();
    }

    @GraphQLField
    @GraphQLName("property")
    public String getProperty() {
        return target.property();
    }

    @GraphQLField
    @GraphQLName("language")
    public String getLanguage() {
        return target.language();
    }

    @GraphQLField
    @GraphQLName("locator")
    @GraphQLNonNull
    public List<GqlEntry> getLocator() {
        return GqlEntry.of(target.extra());
    }
}
