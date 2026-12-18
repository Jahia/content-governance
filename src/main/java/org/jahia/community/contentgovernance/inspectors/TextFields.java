package org.jahia.community.contentgovernance.inspectors;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.jcr.nodetype.NoSuchNodeTypeException;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.services.content.nodetypes.ExtendedNodeType;
import org.jahia.services.content.nodetypes.ExtendedPropertyDefinition;
import org.jahia.services.content.nodetypes.NodeTypeRegistry;
import org.jahia.services.content.nodetypes.SelectorType;

@FunctionalInterface
interface TextFields {

    List<String> richText(Subject subject);

    TextFields DEFINITIONS = subject -> {
        List<String> types = new ArrayList<>(subject.values("jcr:primaryType"));
        types.addAll(subject.values("jcr:mixinTypes"));
        Set<String> names = new LinkedHashSet<>();
        NodeTypeRegistry registry = NodeTypeRegistry.getInstance();
        for (String type : types) {
            ExtendedNodeType nodeType;
            try {
                nodeType = registry.getNodeType(type);
            } catch (NoSuchNodeTypeException e) {
                continue;
            }
            for (ExtendedPropertyDefinition definition : nodeType.getPropertyDefinitions()) {
                if (definition.getSelector() == SelectorType.RICHTEXT && !"*".equals(definition.getName())) {
                    names.add(definition.getName());
                }
            }
        }
        return List.copyOf(names);
    };
}
