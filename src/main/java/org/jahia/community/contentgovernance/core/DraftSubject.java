package org.jahia.community.contentgovernance.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import javax.jcr.RepositoryException;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.nodetypes.ExtendedNodeType;
import org.jahia.services.content.nodetypes.NodeTypeRegistry;

record DraftSubject(
        Subject saved,
        String language,
        String primaryType,
        List<String> mixins,
        Predicate<String> addedTypes,
        Map<String, List<String>> draftValues)
        implements Subject {

    static final String PRIMARY_TYPE = "jcr:primaryType";
    static final String MIXIN_TYPES = "jcr:mixinTypes";

    DraftSubject {
        mixins = List.copyOf(mixins);
        draftValues = Map.copyOf(draftValues);
    }

    static DraftSubject of(
            JCRNodeWrapper saved,
            String nodeType,
            Collection<String> mixins,
            String language,
            Map<String, List<String>> draftValues)
            throws RepositoryException {
        List<String> added = new ArrayList<>(mixins);
        if (saved == null) {
            added.add(nodeType);
        }
        NodeTypeRegistry registry = NodeTypeRegistry.getInstance();
        List<ExtendedNodeType> types = new ArrayList<>();
        for (String name : added) {
            types.add(registry.getNodeType(name));
        }
        Predicate<String> addedTypes = type -> types.stream().anyMatch(t -> t.isNodeType(type));
        return new DraftSubject(
                saved == null ? null : new NodeSubject(saved, language),
                language,
                saved == null ? nodeType : null,
                List.copyOf(mixins),
                addedTypes,
                draftValues);
    }

    @Override
    public String nodeUuid() {
        return saved == null ? null : saved.nodeUuid();
    }

    @Override
    public boolean isNodeType(String type) {
        return addedTypes.test(type) || saved != null && saved.isNodeType(type);
    }

    @Override
    public List<String> values(String name) {
        if (draftValues.containsKey(name)) {
            return draftValues.get(name);
        }
        if (PRIMARY_TYPE.equals(name) && primaryType != null) {
            return List.of(primaryType);
        }
        List<String> savedValues = saved == null ? List.of() : saved.values(name);
        if (MIXIN_TYPES.equals(name) && !mixins.isEmpty()) {
            Set<String> all = new LinkedHashSet<>(savedValues);
            all.addAll(mixins);
            return List.copyOf(all);
        }
        return savedValues;
    }
}
