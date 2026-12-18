package org.jahia.community.contentgovernance.core;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.IssueCount;

public record StoredCounts(
        List<CheckGroup> groups,
        List<MainResourcePath> mainResources,
        List<IssueCount> counts,
        Map<String, Instant> lastAudits) {}
