package org.jahia.community.contentgovernance.core;

import java.util.List;
import org.jahia.community.contentgovernance.api.RunningAudit;

public record MainResourceIssues(
        String uuid, String path, StoredIssues stored, List<RunningAudit> running, List<RunningAudit> expired) {}
