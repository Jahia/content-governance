package org.jahia.community.contentgovernance.api;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public interface IssueStore {
    void replace(List<Replacement> replacements);

    List<StoredAudit> findByMainResources(Collection<String> mainResourceUuids, String language);

    List<IssueCount> countIssues(Collection<String> mainResourceUuids, String language);

    Set<String> findAudited(Collection<String> mainResourceUuids, String language);

    void start(RunningAudit audit);

    void expire(Stamp stamp);

    List<RunningAudit> findRunning(Collection<String> mainResourceUuids, String language);

    void deleteMainResources(Collection<String> mainResourceUuids);

    void deleteRules(Collection<String> ruleUuids);
}
