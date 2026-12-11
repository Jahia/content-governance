package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.IssueCount;
import org.jahia.community.contentgovernance.api.Rule;

import java.util.List;
import java.util.Set;

public record StoredCounts(List<Rule> rules, List<MainResourcePath> mainResources, List<IssueCount> counts,
        Set<String> audited) {
}
