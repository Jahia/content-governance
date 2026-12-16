package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.List;
import javax.jcr.AccessDeniedException;
import javax.jcr.ItemNotFoundException;
import javax.jcr.PathNotFoundException;
import javax.jcr.RepositoryException;
import javax.jcr.nodetype.ConstraintViolationException;
import org.jahia.community.contentgovernance.api.Target;
import org.jahia.modules.graphql.provider.dxm.node.GqlJcrNode;
import org.jahia.modules.graphql.provider.dxm.node.SpecializedTypesHandler;
import org.jahia.modules.graphql.provider.dxm.nodetype.GqlJcrPropertyDefinition;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.nodetypes.ExtendedPropertyDefinition;

@GraphQLName("ContentGovernanceTarget")
public class GqlTarget {

    @FunctionalInterface
    interface Nodes {
        JCRNodeWrapper read(String uuidOrPath) throws RepositoryException;
    }

    private final Target target;
    private final Nodes nodes;

    GqlTarget(Target target, Nodes nodes) {
        this.target = target;
        this.nodes = nodes;
    }

    @GraphQLField
    @GraphQLName("nodeUuid")
    public String getNodeUuid() {
        return target.nodeUuid();
    }

    @GraphQLField
    @GraphQLName("node")
    @GraphQLDescription("The node of the issue, read in the session of the reader; null when the issue has no node, or"
            + " when its node no longer exists or the reader cannot read it")
    public GqlJcrNode getNode() {
        return gqlNode(target.nodeUuid(), nodes);
    }

    @GraphQLField
    @GraphQLName("property")
    public String getProperty() {
        return target.property();
    }

    @GraphQLField
    @GraphQLName("propertyDefinition")
    @GraphQLDescription("The definition of the property of the issue on its node; null when the issue names no"
            + " property, when its node cannot be read, or when no type of the node defines the property")
    public GqlJcrPropertyDefinition getPropertyDefinition() {
        if (target.property() == null) {
            return null;
        }
        try {
            JCRNodeWrapper node = jcrNode(target.nodeUuid(), nodes);
            ExtendedPropertyDefinition definition =
                    node == null ? null : node.getApplicablePropertyDefinition(target.property());
            return definition == null ? null : new GqlJcrPropertyDefinition(definition);
        } catch (ConstraintViolationException e) {
            return null;
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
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

    static GqlJcrNode gqlNode(String uuidOrPath, Nodes nodes) {
        try {
            JCRNodeWrapper node = jcrNode(uuidOrPath, nodes);
            return node == null ? null : SpecializedTypesHandler.getNode(node);
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    static JCRNodeWrapper jcrNode(String uuidOrPath, Nodes nodes) throws RepositoryException {
        if (uuidOrPath == null) {
            return null;
        }
        try {
            return nodes.read(uuidOrPath);
        } catch (ItemNotFoundException | PathNotFoundException | AccessDeniedException e) {
            return null;
        }
    }
}
