package org.jahia.community.contentgovernance.audit.graphql;

import org.jahia.community.contentgovernance.audit.model.AuditRun;
import org.jahia.community.contentgovernance.audit.model.AuditSummary;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A stored run as a client reads it: its tab, when and by whom it ran, its issues and what it stores. */
class GqlAuditRunTest {

    @Test
    @DisplayName("a run gives the instant it ran at as ISO-8601, its author, its summary and what it stores")
    void run_givesItsFields() {
        long at = Instant.parse("2026-12-02T09:30:00.250Z").toEpochMilli();
        GqlAuditRun run = new GqlAuditRun(new AuditRun("audit", at, "jane", new AuditSummary(Map.of("seo", 2), 2, 0),
                "{\"seo\":{}}"));

        assertThat(run.getTab()).isEqualTo("audit");
        assertThat(run.getAuditedAt()).isEqualTo("2026-12-02T09:30:00.250Z");
        assertThat(run.getAuditedBy()).isEqualTo("jane");
        assertThat(run.getSummary().getTotal()).isEqualTo(2);
        assertThat(run.getResults()).isEqualTo("{\"seo\":{}}");
    }

    @Test
    @DisplayName("an older run carries no results: only the newest run of a tab does")
    void olderRun_hasNoResults() {
        GqlAuditRun run = new GqlAuditRun(new AuditRun("geo", 0L, null, new AuditSummary(Map.of(), 0, -1), null));

        assertThat(run.getResults()).isNull();
        assertThat(run.getAuditedBy()).isNull();
        assertThat(run.getAuditedAt()).isEqualTo("1970-01-01T00:00:00Z");
    }
}
