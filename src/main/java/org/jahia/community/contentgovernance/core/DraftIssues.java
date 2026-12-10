package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Rule;

import java.util.List;

public record DraftIssues(List<Rule> rules, List<Issue> issues) {
}
