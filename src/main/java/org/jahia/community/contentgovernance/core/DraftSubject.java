package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.nodetypes.ExtendedNodeType;
import org.jahia.services.content.nodetypes.NodeTypeRegistry;

import javax.jcr.RepositoryException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

record DraftSubject(Subject saved, String language, Predicate<String> addedTypes,
        Map<String, List<String>> draftValues) implements Subject {

    DraftSubject {
        draftValues = Map.copyOf(draftValues);
    }

    static DraftSubject of(JCRNodeWrapper saved, String nodeType, Collection<String> mixins, String language,
            Map<String, List<String>> draftValues) throws RepositoryException {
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
        return new DraftSubject(saved == null ? null : new NodeSubject(saved, language), language, addedTypes,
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
        return saved == null ? List.of() : saved.values(name);
    }
}
