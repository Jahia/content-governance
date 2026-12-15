package org.jahia.community.contentgovernance.core;

import java.util.List;
import java.util.Set;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.IssueCount;

public record StoredCounts(
        List<CheckGroup> groups, List<MainResourcePath> mainResources, List<IssueCount> counts, Set<String> audited) {}
