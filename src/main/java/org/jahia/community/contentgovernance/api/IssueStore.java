package org.jahia.community.contentgovernance.api;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface IssueStore {
    void replace(List<Replacement> replacements);

    List<StoredAudit> findByMainResources(Collection<String> mainResourceUuids, String language);

    /** Leaves out the issues of a graded check that pass no threshold. */
    List<IssueCount> countIssues(
            Collection<String> mainResourceUuids, String language, Collection<GradedCheck> gradedChecks);

    /** The start of the last audit of each main resource audited in the language, as the state reads it. */
    Map<String, Instant> findLastAudits(Collection<String> mainResourceUuids, String language);

    void start(RunningAudit audit);

    void expire(Stamp stamp);

    List<RunningAudit> findRunning(Collection<String> mainResourceUuids, String language);

    /** The live and the expired running audits of every half of the audit. */
    List<RunningAudit> findRunningByAuditId(String auditId);

    void deleteMainResources(Collection<String> mainResourceUuids);

    void deleteGroups(Collection<String> groupUuids);

    record GradedCheck(String groupUuid, String checkId, Check.Graded check) {}
}
