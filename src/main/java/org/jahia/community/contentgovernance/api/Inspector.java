package org.jahia.community.contentgovernance.api;

import java.util.List;

public sealed interface Inspector permits ServerInspector, ForeignInspector {
    String ruleNodeType();

    Scope scope();

    List<String> checkIds();

    IssueMessages messages();

    default boolean labelsChecksWithRuleTitle() {
        return false;
    }
}
