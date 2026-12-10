package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.StoredAudit;

import java.util.List;

public record StoredIssues(List<Rule> rules, List<StoredAudit> audits) {
}
