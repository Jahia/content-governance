package org.jahia.community.contentgovernance.api;

import java.util.Map;
import java.util.Objects;

public record Issue(String groupUuid, String checkId, Target target, Map<String, String> data) {
    public Issue {
        Objects.requireNonNull(groupUuid);
        Objects.requireNonNull(checkId);
        Objects.requireNonNull(target);
        data = data == null ? Map.of() : Map.copyOf(data);
    }
}
