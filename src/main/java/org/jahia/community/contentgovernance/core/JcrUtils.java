package org.jahia.community.contentgovernance.core;

import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.nodetypes.ExtendedNodeType;
import org.jahia.services.content.nodetypes.ExtendedPropertyDefinition;
import org.jahia.services.content.nodetypes.NodeTypeRegistry;

import javax.jcr.Property;
import javax.jcr.PropertyIterator;
import javax.jcr.PropertyType;
import javax.jcr.RepositoryException;
import javax.jcr.Value;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class JcrUtils {

    static final String PAGE = "jnt:page";
    static final String MAIN_RESOURCE = "jmix:mainResource";

    private JcrUtils() {
    }

    static boolean isMainResource(JCRNodeWrapper node) throws RepositoryException {
        return node.isNodeType(PAGE) || node.isNodeType(MAIN_RESOURCE);
    }

    static String mainResourcesQuery(String sitePath) {
        // The JCR-SQL2 of Jahia has no UNION and does not sort on jcr:path.
        List<String> conditions = new ArrayList<>();
        conditions.add("n.[jcr:primaryType] = '" + PAGE + "'");
        for (ExtendedNodeType type : NodeTypeRegistry.getInstance().getAllNodeTypes()) {
            if (!type.isMixin() && type.isNodeType(MAIN_RESOURCE)) {
                conditions.add("n.[jcr:primaryType] = '" + type.getName() + "'");
            }
        }
        conditions.add("n.[jcr:mixinTypes] = '" + MAIN_RESOURCE + "'");
        return "SELECT * FROM [nt:base] AS n WHERE ISDESCENDANTNODE(n, '" + sitePath + "') AND ("
                + String.join(" OR ", conditions) + ") ORDER BY n.[jcr:created], n.[jcr:uuid]";
    }

    static Map<String, List<String>> properties(JCRNodeWrapper node) throws RepositoryException {
        Map<String, List<String>> properties = new HashMap<>();
        PropertyIterator iterator = node.getProperties();
        while (iterator.hasNext()) {
            Property property = iterator.nextProperty();
            if (property.getType() != PropertyType.BINARY) {
                properties.put(property.getName(), values(property));
            }
        }
        return properties;
    }

    static Map<String, List<String>> defaults(ExtendedNodeType type) throws RepositoryException {
        Map<String, List<String>> defaults = new HashMap<>();
        for (ExtendedPropertyDefinition definition : type.getPropertyDefinitions()) {
            Value[] values = definition.hasDynamicDefaultValues() ? null : definition.getDefaultValues();
            if (values == null || values.length == 0) {
                continue;
            }
            List<String> strings = new ArrayList<>();
            for (Value value : values) {
                strings.add(value.getString());
            }
            defaults.put(definition.getName(), strings);
        }
        return defaults;
    }

    static List<String> values(Property property) throws RepositoryException {
        if (property.getType() == PropertyType.BINARY) {
            return List.of();
        }
        if (!property.isMultiple()) {
            return List.of(property.getValue().getString());
        }
        List<String> values = new ArrayList<>();
        for (Value value : property.getValues()) {
            values.add(value.getString());
        }
        return values;
    }
}
