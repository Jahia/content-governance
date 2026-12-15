package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.ArrayList;
import java.util.List;

@GraphQLName("ContentGovernanceDomain")
@GraphQLDescription("The domain of a group: the folders from contents/content-governance of its site to the group")
public class GqlDomain {

    private final List<String> names;
    private final Domains domains;

    GqlDomain(List<String> names, Domains domains) {
        this.names = names;
        this.domains = domains;
    }

    @GraphQLField
    @GraphQLName("path")
    @GraphQLNonNull
    @GraphQLDescription("The path of the domain from contents/content-governance, such as seo or accessibility/forms;"
            + " a site group and a system group with the same path are in the same domain")
    public String getPath() {
        return String.join("/", names);
    }

    @GraphQLField
    @GraphQLName("levels")
    @GraphQLNonNull
    @GraphQLDescription("Each folder of the path, from the first level, the tab of the panel, down to the group")
    public List<GqlDomainLevel> getLevels() {
        List<GqlDomainLevel> levels = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            levels.add(new GqlDomainLevel(names.get(i), String.join("/", names.subList(0, i + 1)), domains));
        }
        return levels;
    }
}
