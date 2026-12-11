package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.RunningAudit;

import java.util.List;

public record MainResourceIssues(String uuid, String path, StoredIssues stored, List<RunningAudit> running,
        List<RunningAudit> expired) {
}
