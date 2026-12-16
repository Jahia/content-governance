package org.jahia.community.contentgovernance.api;

import java.util.List;

public interface Subject {
    String nodeUuid();

    String language();

    boolean isNodeType(String type);

    List<String> values(String name);

    default RenderedPage renderedPage() {
        return RenderedPage.NONE;
    }

    default String property(String name) {
        List<String> values = values(name);
        return values.isEmpty() ? null : values.get(0);
    }
}
