package org.jahia.community.contentgovernance.api;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface IssueStore {
    void replace(List<Replacement> replacements);

    List<StoredAudit> findByMainResources(Collection<String> mainResourceUuids, String language);

    /** Leaves out the issues of a graded check that pass no threshold. */
    List<IssueCount> countIssues(
            Collection<String> mainResourceUuids, String language, Collection<GradedCheck> gradedChecks);

    Set<String> findAudited(Collection<String> mainResourceUuids, String language);

    void start(RunningAudit audit);

    void expire(Stamp stamp);

    List<RunningAudit> findRunning(Collection<String> mainResourceUuids, String language);

    void deleteMainResources(Collection<String> mainResourceUuids);

    void deleteGroups(Collection<String> groupUuids);

    record GradedCheck(String groupUuid, String checkId, Check.Graded check) {}
}
