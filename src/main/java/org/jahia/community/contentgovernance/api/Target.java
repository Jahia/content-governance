package org.jahia.community.contentgovernance.api;

import java.util.Map;

public record Target(String nodeUuid, String property, String language, Map<String, String> extra) {
    public Target {
        extra = extra == null ? Map.of() : Map.copyOf(extra);
    }

    public static Target node(String nodeUuid) {
        return new Target(nodeUuid, null, null, Map.of());
    }

    public static Target property(String nodeUuid, String property, String language) {
        return new Target(nodeUuid, property, language, Map.of());
    }
}
