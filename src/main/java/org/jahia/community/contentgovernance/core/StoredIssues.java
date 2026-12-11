package org.jahia.community.contentgovernance.core;

import java.util.List;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.StoredAudit;

public record StoredIssues(List<Rule> rules, List<StoredAudit> audits) {}
