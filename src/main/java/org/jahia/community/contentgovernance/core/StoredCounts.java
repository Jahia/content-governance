package org.jahia.community.contentgovernance.core;

import java.util.List;
import java.util.Set;
import org.jahia.community.contentgovernance.api.IssueCount;
import org.jahia.community.contentgovernance.api.Rule;

public record StoredCounts(
        List<Rule> rules, List<MainResourcePath> mainResources, List<IssueCount> counts, Set<String> audited) {}
