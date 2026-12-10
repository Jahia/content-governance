package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.Rule;

import java.util.List;

public record PageAuditReport(ForeignAudit foreignAudit, List<Rule> foreignRules) {
}
