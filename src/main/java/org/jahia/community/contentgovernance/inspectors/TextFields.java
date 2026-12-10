package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.services.content.nodetypes.ExtendedNodeType;
import org.jahia.services.content.nodetypes.ExtendedPropertyDefinition;
import org.jahia.services.content.nodetypes.NodeTypeRegistry;
import org.jahia.services.content.nodetypes.SelectorType;

import javax.jcr.PropertyType;
import javax.jcr.nodetype.NoSuchNodeTypeException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** The text properties of a subject, read from the definitions of its primary type and its mixins. */
interface TextFields {

    /** The properties that a contributor writes in a rich text editor. */
    List<String> richText(Subject subject);

    /** The properties that a contributor writes as text on several lines. */
    List<String> multiLine(Subject subject);

    /** The translatable properties that a contributor writes as text on one line, such as a title. */
    List<String> singleLine(Subject subject);

    /**
     * The property that holds the title: {@code jcr:title} on a type with {@code mix:title}, else the primary item of
     * the primary type when it is a string, such as {@code title}; null when the type has no title.
     */
    String title(Subject subject);

    TextFields DEFINITIONS = new TextFields() {
        @Override
        public List<String> richText(Subject subject) {
            return withSelector(subject, SelectorType.RICHTEXT);
        }

        @Override
        public List<String> multiLine(Subject subject) {
            return withSelector(subject, SelectorType.TEXTAREA);
        }

        @Override
        public List<String> singleLine(Subject subject) {
            return withDefinition(subject, definition -> definition.getSelector() == SelectorType.SMALLTEXT
                    && definition.isInternationalized() && definition.getRequiredType() == PropertyType.STRING);
        }

        @Override
        public String title(Subject subject) {
            if (subject.isNodeType(MIX_TITLE)) {
                return JCR_TITLE;
            }
            for (String type : subject.values("jcr:primaryType")) {
                try {
                    ExtendedNodeType nodeType = NodeTypeRegistry.getInstance().getNodeType(type);
                    String primary = nodeType.getPrimaryItemName();
                    ExtendedPropertyDefinition definition =
                            primary == null ? null : nodeType.getPropertyDefinitionsAsMap().get(primary);
                    if (definition != null && definition.getRequiredType() == PropertyType.STRING) {
                        return primary;
                    }
                } catch (NoSuchNodeTypeException e) {
                    return null;
                }
            }
            return null;
        }
    };

    String MIX_TITLE = "mix:title";
    String JCR_TITLE = "jcr:title";

    private static List<String> withSelector(Subject subject, int selector) {
        return withDefinition(subject, definition -> definition.getSelector() == selector);
    }

    private static List<String> withDefinition(Subject subject, Predicate<ExtendedPropertyDefinition> accepted) {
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
                if (accepted.test(definition) && !"*".equals(definition.getName())) {
                    names.add(definition.getName());
                }
            }
        }
        return List.copyOf(names);
    }
}
