package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import org.jahia.community.contentgovernance.api.Origin;
import org.jahia.community.contentgovernance.api.Stamp;
import org.junit.jupiter.api.Test;

class GqlAuditStateTest {

    private static Stamp server(String auditId) {
        return new Stamp("site", "page", "en", Origin.SERVER, "tester", auditId, Instant.EPOCH);
    }

    private static Stamp foreign(String auditId) {
        return new Stamp("site", "page", "en", Origin.FOREIGN, "tester", auditId, Instant.EPOCH);
    }

    @Test
    void runsWhileAHalfRunsWhicheverEndedFirst() {
        assertEquals(
                GqlAuditState.RUNNING, GqlAuditState.of("a", List.of(server("a")), List.of(foreign("a")), List.of()));
        assertEquals(
                GqlAuditState.RUNNING, GqlAuditState.of("a", List.of(foreign("a")), List.of(server("a")), List.of()));
    }

    @Test
    void isStoredOnceTheServerHalfStoredAndNoHalfRuns() {
        assertEquals(
                GqlAuditState.STORED,
                GqlAuditState.of("a", List.of(server("old"), server("a"), foreign("a")), List.of(), List.of()));
        assertEquals(
                GqlAuditState.STORED,
                GqlAuditState.of("a", List.of(server("a"), foreign("old")), List.of(server("other")), List.of()));
    }

    @Test
    void isLostAsSoonAsAHalfExpiredEvenWhileTheOtherRuns() {
        assertEquals(GqlAuditState.LOST, GqlAuditState.of("a", List.of(), List.of(server("a")), List.of(foreign("a"))));
        assertEquals(GqlAuditState.LOST, GqlAuditState.of("a", List.of(server("a")), List.of(), List.of(foreign("a"))));
    }

    @Test
    void aHalfThatALaterAuditReplacedIsLostWhileTheLaterAuditRunsThenStores() {
        List<Stamp> replaced = List.of(foreign("a"));
        assertEquals(
                GqlAuditState.LOST,
                GqlAuditState.of("a", List.of(server("a")), List.of(server("b"), foreign("b")), replaced));
        assertEquals(
                GqlAuditState.RUNNING,
                GqlAuditState.of("b", List.of(server("a")), List.of(server("b"), foreign("b")), replaced));

        assertEquals(
                GqlAuditState.LOST, GqlAuditState.of("a", List.of(server("b"), foreign("b")), List.of(), replaced));
        assertEquals(
                GqlAuditState.STORED, GqlAuditState.of("b", List.of(server("b"), foreign("b")), List.of(), replaced));
    }

    @Test
    void isLostWhenTheServerHalfNeitherRunsNorStored() {
        assertEquals(
                GqlAuditState.LOST,
                GqlAuditState.of("a", List.of(foreign("a"), server("newer")), List.of(), List.of()));
        assertEquals(GqlAuditState.LOST, GqlAuditState.of("unknown", List.of(), List.of(), List.of()));
    }
}
