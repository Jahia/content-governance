package org.jahia.community.contentgovernance.api;

import java.util.List;
import java.util.Map;
import java.util.Set;

public sealed interface Inspector permits ServerInspector, ForeignInspector {
    /** The group types that it serves: each declares in definitions.cnd its share of {@link #checkIds()}. */
    Set<String> groupNodeTypes();

    Scope scope();

    List<String> checkIds();

    /** The checks of {@link #checkIds()} that hold thresholds in place of a severity. */
    default Map<String, Direction> numericChecks() {
        return Map.of();
    }

    IssueMessages messages();
}
