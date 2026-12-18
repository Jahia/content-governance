package org.jahia.community.contentgovernance.core;

import java.util.List;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.StoredAudit;

public record StoredIssues(List<CheckGroup> groups, List<StoredAudit> audits) {}
