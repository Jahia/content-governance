package org.jahia.community.contentgovernance.audit.graphql;

import org.jahia.community.contentgovernance.audit.model.AuditRun;
import org.jahia.community.contentgovernance.audit.model.AuditSummary;
import org.jahia.community.contentgovernance.audit.model.AuditedPage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A row of the site dashboard: the page as it is now, its latest audit, and the issues of the audit before. */
class GqlAuditedPageTest {

    private static final AuditRun LAST = new AuditRun("audit", 0L, "jane", new AuditSummary(Map.of("seo", 3), 3, -1), null);

    @Test
    @DisplayName("a page gives its path and title now, not the ones it had when it was audited")
    void page_givesItsPathAndTitleNow() {
        GqlAuditedPage page = new GqlAuditedPage(new AuditedPage("8f1c", "/sites/digitall/old", "Old", LAST, 5),
                "/sites/digitall/new", "New");

        assertThat(page.getPath()).isEqualTo("/sites/digitall/new");
        assertThat(page.getTitle()).isEqualTo("New");
        assertThat(page.getLastAudit().getSummary().getTotal()).isEqualTo(3);
        assertThat(page.getPreviousTotal()).isEqualTo(5);
    }

    @Test
    @DisplayName("a page audited once has no previous total: null, never -1, while 0 is a total")
    void pageAuditedOnce_hasNoPreviousTotal() {
        assertThat(new GqlAuditedPage(new AuditedPage("8f1c", "/sites/digitall/home", null, LAST, -1),
                "/sites/digitall/home", null).getPreviousTotal()).isNull();
        assertThat(new GqlAuditedPage(new AuditedPage("8f1c", "/sites/digitall/home", null, LAST, 0),
                "/sites/digitall/home", null).getPreviousTotal()).isZero();
    }
}
