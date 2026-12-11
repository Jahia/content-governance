package org.jahia.community.contentgovernance.core;

import java.util.List;
import org.jahia.community.contentgovernance.api.Rule;

public record PageAuditReport(ForeignAudit foreignAudit, List<Rule> foreignRules) {}
