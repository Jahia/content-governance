package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.LinkedHashSet;
import java.util.List;
import org.jahia.community.contentgovernance.core.CheckGroupLoader;
import org.jahia.modules.graphql.provider.dxm.node.GqlJcrNode;

@GraphQLName("ContentGovernanceGroupRoot")
@GraphQLDescription("The content folder of a site that holds its groups of checks of one scope")
public class GqlGroupRoot {

    private final String siteKey;
    private final String path;
    private final GqlTarget.Nodes nodes;

    GqlGroupRoot(String siteKey, String path, GqlTarget.Nodes nodes) {
        this.siteKey = siteKey;
        this.path = path;
        this.nodes = nodes;
    }

    static List<GqlGroupRoot> of(String siteKey, GqlScope scope, GqlTarget.Nodes nodes) {
        return new LinkedHashSet<>(List.of(CheckGroupLoader.SYSTEM_SITE, siteKey))
                .stream()
                        .map(owner -> new GqlGroupRoot(owner, rootOf(owner, scope), nodes))
                        .toList();
    }

    private static String rootOf(String owner, GqlScope scope) {
        return scope == GqlScope.SITE ? CheckGroupLoader.siteRootOf(owner) : CheckGroupLoader.domainRootOf(owner);
    }

    @GraphQLField
    @GraphQLName("siteKey")
    @GraphQLNonNull
    @GraphQLDescription("The site of the folder: the site itself, or the system site, whose groups apply to every site")
    public String getSiteKey() {
        return siteKey;
    }

    @GraphQLField
    @GraphQLName("path")
    @GraphQLNonNull
    public String getPath() {
        return path;
    }

    @GraphQLField
    @GraphQLName("node")
    @GraphQLDescription("The folder, read in the session of the reader; null when it does not exist or the reader"
            + " cannot read it")
    public GqlJcrNode getNode() {
        return GqlTarget.gqlNode(path, nodes);
    }
}
