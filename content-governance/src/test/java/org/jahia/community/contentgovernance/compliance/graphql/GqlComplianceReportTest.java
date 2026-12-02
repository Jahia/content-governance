package org.jahia.community.contentgovernance.compliance.graphql;

import org.jahia.community.contentgovernance.compliance.model.ComplianceReport;
import org.jahia.community.contentgovernance.compliance.model.Glossary;
import org.jahia.community.contentgovernance.compliance.model.IssueOrigin;
import org.jahia.community.contentgovernance.compliance.model.ScanStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** The report of the scan of a page, as the Compliance section of the drawer reads it. */
class GqlComplianceReportTest {

    @Test
    @DisplayName("a report gives the page, the language, the outcome, the folders of rules applied and every issue")
    void report_givesItsFields() {
        GqlComplianceReport report = new GqlComplianceReport(new ComplianceReport("/sites/digitall/home", "fr",
                ScanStatus.ISSUES, 12, true,
                List.of(new Glossary("/sites/digitall/contents/legal", "a1", "Legal", 3),
                        new Glossary("/sites/systemsite/contents/terms", null, null, 1)),
                List.of(GqlComplianceIssueTest.issue(null, IssueOrigin.SHARED))));

        assertThat(report.getPagePath()).isEqualTo("/sites/digitall/home");
        assertThat(report.getLanguage()).isEqualTo("fr");
        assertThat(report.getStatus()).isEqualTo(GqlScanStatus.ISSUES);
        assertThat(report.getScannedContents()).isEqualTo(12);
        assertThat(report.isTruncated()).isTrue();
        assertThat(report.getGlossaries()).extracting(GqlGlossary::getPath, GqlGlossary::getUuid, GqlGlossary::getTitle,
                        GqlGlossary::getTermCount)
                .as("a folder that the caller cannot read has no identifier")
                .containsExactly(tuple("/sites/digitall/contents/legal", "a1", "Legal", 3),
                        tuple("/sites/systemsite/contents/terms", null, null, 1));
        assertThat(report.getIssues()).extracting(GqlComplianceIssue::getOrigin).containsExactly(GqlIssueOrigin.SHARED);
    }

    @ParameterizedTest
    @EnumSource(ScanStatus.class)
    @DisplayName("every outcome of the model has the value of the same name in the schema")
    void everyStatus_hasItsValueInTheSchema(ScanStatus status) {
        GqlComplianceReport report = new GqlComplianceReport(new ComplianceReport("/sites/digitall/home", "en", status, 0,
                false, List.of(), List.of()));

        assertThat(report.getStatus().name()).isEqualTo(status.name());
    }
}
