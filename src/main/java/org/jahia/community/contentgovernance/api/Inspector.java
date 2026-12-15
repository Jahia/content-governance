package org.jahia.community.contentgovernance.api;

import java.util.List;
import java.util.Map;

public sealed interface Inspector permits ServerInspector, ForeignInspector {
    String ruleNodeType();

    Scope scope();

    List<String> checkIds();

    /** The checks of {@link #checkIds()} that hold thresholds in place of a severity. */
    default Map<String, Direction> numericChecks() {
        return Map.of();
    }

    IssueMessages messages();

    default boolean labelsChecksWithRuleTitle() {
        return false;
    }
}
