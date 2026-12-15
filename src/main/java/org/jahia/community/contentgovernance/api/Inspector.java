package org.jahia.community.contentgovernance.api;

import java.util.List;
import java.util.Map;
import java.util.Set;

public sealed interface Inspector permits ServerInspector, ForeignInspector {
    /** Each declares in definitions.cnd its share of {@link #checkIds()}. */
    Set<String> groupNodeTypes();

    Scope scope();

    List<String> checkIds();

    default Map<String, Direction> numericChecks() {
        return Map.of();
    }

    IssueMessages messages();
}
