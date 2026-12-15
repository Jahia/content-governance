package org.jahia.community.contentgovernance.api;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface IssueStore {
    void replace(List<Replacement> replacements);

    List<StoredAudit> findByMainResources(Collection<String> mainResourceUuids, String language);

    /**
     * Counts the issues of each check. The issues of a graded check are counted by band, the severity of their measure,
     * and the ones past no threshold are left out.
     */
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
