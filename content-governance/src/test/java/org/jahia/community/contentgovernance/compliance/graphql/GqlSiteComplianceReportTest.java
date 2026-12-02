package org.jahia.community.contentgovernance.compliance.graphql;

import org.jahia.community.contentgovernance.compliance.model.Glossary;
import org.jahia.community.contentgovernance.compliance.model.IssueOrigin;
import org.jahia.community.contentgovernance.compliance.model.LocationKind;
import org.jahia.community.contentgovernance.compliance.model.LocationReport;
import org.jahia.community.contentgovernance.compliance.model.ScanStatus;
import org.jahia.community.contentgovernance.compliance.model.SiteComplianceReport;
import org.jahia.community.contentgovernance.compliance.model.TermUsage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The report of the scan of a whole site, as the compliance dashboard reads it. */
class GqlSiteComplianceReportTest {

    @Test
    @DisplayName("a site report gives what it read and skipped, its locations in their order and its terms")
    void siteReport_givesItsFields() {
        GqlSiteComplianceReport report = new GqlSiteComplianceReport(new SiteComplianceReport("digitall", "en",
                ScanStatus.ISSUES, 7, 40, 2, true, List.of(new Glossary("/sites/digitall/contents/legal", "a1", "Legal", 3)),
                List.of(new LocationReport("/sites/digitall/home", "p1", "Home", LocationKind.PAGE, "Page",
                                List.of(GqlComplianceIssueTest.issue(null, IssueOrigin.PAGE))),
                        new LocationReport("/sites/digitall/contents/news", "c1", "News", LocationKind.CONTENT, "News",
                                List.of(GqlComplianceIssueTest.issue(null, IssueOrigin.PAGE)))),
                List.of(new TermUsage("compliance.click-here", "click here", null, "Name the target", "read", 4, 2))));

        assertThat(report.getSiteKey()).isEqualTo("digitall");
        assertThat(report.getLanguage()).isEqualTo("en");
        assertThat(report.getStatus()).isEqualTo(GqlScanStatus.ISSUES);
        assertThat(report.getScannedPages()).isEqualTo(7);
        assertThat(report.getScannedContents()).isEqualTo(40);
        assertThat(report.getSkippedLocations()).isEqualTo(2);
        assertThat(report.isTruncated()).isTrue();
        assertThat(report.getGlossaries()).extracting(GqlGlossary::getTitle).containsExactly("Legal");
        assertThat(report.getLocations()).extracting(GqlComplianceLocation::getKind)
                .containsExactly(GqlLocationKind.PAGE, GqlLocationKind.CONTENT);
        assertThat(report.getTerms()).extracting(GqlTermUsage::getRuleId).containsExactly("compliance.click-here");
    }
}
