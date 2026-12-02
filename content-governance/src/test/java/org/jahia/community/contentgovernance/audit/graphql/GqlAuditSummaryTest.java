package org.jahia.community.contentgovernance.audit.graphql;

import org.jahia.community.contentgovernance.audit.model.AuditSummary;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** The issues of a stored run as the drawer, the dashboard and exportAudits.js read them. */
class GqlAuditSummaryTest {

    @Test
    @DisplayName("the counts keep the order of the tabs of the drawer, with their total and the serious accessibility issues")
    void summary_givesTheCountsInTheOrderOfTheTabs() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("accessibility", 2);
        counts.put("seo", 1);
        counts.put("links", 0);

        GqlAuditSummary summary = new GqlAuditSummary(new AuditSummary(counts, 3, 2));

        assertThat(summary.getCounts()).extracting(GqlAuditSummary.GqlTabCount::getTab, GqlAuditSummary.GqlTabCount::getCount)
                .containsExactly(tuple("accessibility", 2), tuple("seo", 1), tuple("links", 0));
        assertThat(summary.getTotal()).isEqualTo(3);
        assertThat(summary.getSeriousAccessibility()).isEqualTo(2);
    }

    @Test
    @DisplayName("a run that did not count the serious accessibility issues gives null, never -1")
    void summary_withNoSeriousCount() {
        GqlAuditSummary summary = new GqlAuditSummary(new AuditSummary(Map.of("geo", 4), 4, -1));

        assertThat(summary.getSeriousAccessibility()).isNull();
        assertThat(new GqlAuditSummary(new AuditSummary(Map.of(), 0, 0)).getSeriousAccessibility()).isZero();
    }
}
