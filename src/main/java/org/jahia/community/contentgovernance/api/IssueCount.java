package org.jahia.community.contentgovernance.api;

/** A count of the issues of a check. {@code band} is the severity of the issues of a graded check, else null. */
public record IssueCount(String mainResourceUuid, String groupUuid, String checkId, Severity band, long count) {}
