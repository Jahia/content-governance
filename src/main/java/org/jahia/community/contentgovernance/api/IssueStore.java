package org.jahia.community.contentgovernance.api;

import java.util.Collection;
import java.util.List;

public interface IssueStore {
    void replace(List<Replacement> replacements);

    List<StoredAudit> findByMainResources(Collection<String> mainResourceUuids, String language);

    void start(RunningAudit audit);

    void expire(Stamp stamp);

    List<RunningAudit> findRunning(Collection<String> mainResourceUuids, String language);

    void deleteMainResources(Collection<String> mainResourceUuids);

    void deleteRules(Collection<String> ruleUuids);
}
