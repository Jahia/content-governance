package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.function.Function;
import javax.jcr.RepositoryException;
import javax.jcr.nodetype.NoSuchNodeTypeException;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.services.content.nodetypes.ExtendedNodeType;
import org.jahia.services.content.nodetypes.ExtendedPropertyDefinition;
import org.jahia.services.content.nodetypes.NodeTypeRegistry;

@GraphQLName("ContentGovernanceCheck")
public class GqlCheck {

    private static final ResourceBundle.Control NO_DEFAULT_LOCALE =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private final String id;
    private final CheckGroup group;

    GqlCheck(String id, CheckGroup group) {
        this.id = id;
        this.group = group;
    }

    @GraphQLField
    @GraphQLName("id")
    @GraphQLNonNull
    public String getId() {
        return id;
    }

    @GraphQLField
    @GraphQLName("threshold")
    @GraphQLDescription("The threshold that an audit reports a measure past, the stricter one that the group sets;"
            + " null for a check that is not graded")
    public Long getThreshold() {
        return group.threshold(id);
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
        if (definition != null) {
            return label(candidate -> definition.getLabel(candidate, type), id, locale);
        }
        // A graded check holds no property of its own: the bundle of the module keeps its label under its id.
        String key = nodeType.replace(':', '_') + "." + id;
        return label(candidate -> bundleLabel(key, candidate), id, locale);
    }

    private static String bundleLabel(String key, Locale locale) {
        try {
            return ResourceBundle.getBundle(
                            "resources.content-governance", locale, GqlCheck.class.getClassLoader(), NO_DEFAULT_LOCALE)
                    .getString(key);
        } catch (MissingResourceException e) {
            return null;
        }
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
