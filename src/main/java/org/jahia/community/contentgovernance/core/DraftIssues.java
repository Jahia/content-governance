package org.jahia.community.contentgovernance.core;

import java.util.List;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Rule;

public record DraftIssues(List<Rule> rules, List<Issue> issues) {}
