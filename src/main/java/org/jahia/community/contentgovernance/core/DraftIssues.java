package org.jahia.community.contentgovernance.core;

import java.util.List;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;

public record DraftIssues(List<CheckGroup> groups, List<Issue> issues) {}
