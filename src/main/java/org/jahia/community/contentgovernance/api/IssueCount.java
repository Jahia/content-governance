package org.jahia.community.contentgovernance.api;

public record IssueCount(String mainResourceUuid, String ruleUuid, String checkId, long count) {
}
