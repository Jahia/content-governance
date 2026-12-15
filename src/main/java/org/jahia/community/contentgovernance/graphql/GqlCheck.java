package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import javax.jcr.RepositoryException;
import javax.jcr.nodetype.NoSuchNodeTypeException;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.services.content.nodetypes.ExtendedNodeType;
import org.jahia.services.content.nodetypes.ExtendedPropertyDefinition;
import org.jahia.services.content.nodetypes.NodeTypeRegistry;

@GraphQLName("ContentGovernanceCheck")
public class GqlCheck {

    private final String id;
    private final Severity severity;
    private final CheckGroup group;

    GqlCheck(String id, Severity severity, CheckGroup group) {
        this.id = id;
        this.severity = severity;
        this.group = group;
    }

    @GraphQLField
    @GraphQLName("id")
    @GraphQLNonNull
    public String getId() {
        return id;
    }

    @GraphQLField
    @GraphQLName("severity")
    @GraphQLNonNull
    public String getSeverity() {
        return severity.name();
    }

    @GraphQLField
    @GraphQLName("label")
    @GraphQLDescription("The label of the property of the check on the group type, in the language of the reader, then"
            + " in English; null when neither exists")
    public String getLabel(
            @GraphQLName("interfaceLanguage") @GraphQLDescription("The language of the reader;" + " English by default")
                    String interfaceLanguage) {
        try {
            return propertyLabel(group.nodeType(), Access.interfaceLocale(interfaceLanguage));
        } catch (RepositoryException | RuntimeException e) {
            throw Access.fail(e);
        }
    }

    private String propertyLabel(String nodeType, Locale locale) throws RepositoryException {
        ExtendedNodeType type;
        try {
            type = NodeTypeRegistry.getInstance().getNodeType(nodeType);
        } catch (NoSuchNodeTypeException e) {
            return null;
        }
        ExtendedPropertyDefinition definition =
                type.getPropertyDefinitionsAsMap().get(id);
        return definition == null ? null : label(candidate -> definition.getLabel(candidate, type), id, locale);
    }

    /** Null when Jahia only gives back the name. */
    static String label(Function<Locale, String> labels, String name, Locale locale) {
        for (Locale candidate : List.of(locale, Locale.ENGLISH)) {
            String label = labels.apply(candidate);
            if (label != null && !label.isBlank() && !label.equals(name)) {
                return label;
            }
        }
        return null;
    }
}
