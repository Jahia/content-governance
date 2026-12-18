package org.jahia.community.contentgovernance.core;

import java.util.List;
import org.jahia.community.contentgovernance.api.CheckGroup;

public record PageAuditReport(ForeignAudit foreignAudit, List<CheckGroup> foreignGroups) {}
