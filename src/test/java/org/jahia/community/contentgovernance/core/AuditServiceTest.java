package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.jahia.community.contentgovernance.api.IssueCount;
import org.jahia.community.contentgovernance.api.IssueStore;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Replacement;
import org.jahia.community.contentgovernance.api.RunningAudit;
import org.jahia.community.contentgovernance.api.Stamp;
import org.jahia.community.contentgovernance.api.StoredAudit;
import org.junit.jupiter.api.Test;

class AuditServiceTest {

    private static final class RecordingStore implements IssueStore {
        final List<RunningAudit> running = new ArrayList<>();
        final List<Stamp> expired = new ArrayList<>();

        @Override
        public void expire(Stamp stamp) {
            expired.add(stamp);
        }

        @Override
        public List<RunningAudit> findRunningByAuditId(String auditId) {
            return running.stream()
                    .filter(audit -> audit.stamp().auditId().equals(auditId))
                    .toList();
        }

        @Override
        public void replace(List<Replacement> replacements) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<StoredAudit> findByMainResources(Collection<String> mainResourceUuids, String language) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<IssueCount> countIssues(
                Collection<String> mainResourceUuids, String language, Collection<GradedCheck> gradedChecks) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Map<String, Instant> findLastAudits(Collection<String> mainResourceUuids, String language) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void start(RunningAudit audit) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<RunningAudit> findRunning(Collection<String> mainResourceUuids, String language) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void deleteMainResources(Collection<String> mainResourceUuids) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void deleteGroups(Collection<String> groupUuids) {
            throw new UnsupportedOperationException();
        }
    }

    private final RecordingStore store = new RecordingStore();
    private final ForeignRunner runner = new ForeignRunner(Clock.systemUTC());
    private final AuditService service = new AuditService(store, runner);

    private static Stamp stamp(Origin origin, String user, String auditId) {
        return new Stamp("site", "page", "en", origin, user, auditId, Instant.EPOCH);
    }

    private void running(Stamp stamp) {
        store.running.add(new RunningAudit(stamp, Instant.EPOCH.plusSeconds(900)));
    }

    @Test
    void aSubmissionToAnUnknownForeignAuditExpiresItsForeignHalfOfTheSameUser() {
        running(stamp(Origin.SERVER, "alice", "lost"));
        running(stamp(Origin.FOREIGN, "alice", "lost"));
        running(stamp(Origin.FOREIGN, "alice", "other"));

        assertThrows(ForeignAuditRejectedException.class, () -> service.authenticate("lost", "token", "alice"));

        assertEquals(List.of(stamp(Origin.FOREIGN, "alice", "lost")), store.expired);
    }

    @Test
    void aSubmissionToAnUnknownForeignAuditOfAnotherUserExpiresNothing() {
        running(stamp(Origin.FOREIGN, "alice", "lost"));

        assertThrows(ForeignAuditRejectedException.class, () -> service.authenticate("lost", "token", "bob"));
        assertThrows(ForeignAuditRejectedException.class, () -> service.authenticate(null, "token", "alice"));

        assertEquals(List.of(), store.expired);
    }

    @Test
    void aWrongTokenOrUserOnAnOpenForeignAuditExpiresNothing() {
        ForeignAudit audit = runner.open("alice", "site", "page", "en", "v1", List.of());
        running(stamp(Origin.FOREIGN, "alice", audit.id()));

        assertThrows(ForeignAuditRejectedException.class, () -> service.authenticate(audit.id(), "wrong", "alice"));
        assertThrows(ForeignAuditRejectedException.class, () -> service.authenticate(audit.id(), audit.token(), "bob"));
        assertEquals(audit, service.authenticate(audit.id(), audit.token(), "alice"));

        assertEquals(List.of(), store.expired);
    }
}
