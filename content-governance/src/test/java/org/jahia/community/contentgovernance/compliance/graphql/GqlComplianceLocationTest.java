package org.jahia.community.contentgovernance.compliance.graphql;

import org.jahia.community.contentgovernance.compliance.model.IssueOrigin;
import org.jahia.community.contentgovernance.compliance.model.LocationKind;
import org.jahia.community.contentgovernance.compliance.model.LocationReport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A page or a content item of a site report, with its issues. */
class GqlComplianceLocationTest {

    @Test
    @DisplayName("a location gives the node, its kind and its issues, which it counts")
    void location_givesItsIssuesAndTheirCount() {
        GqlComplianceLocation location = new GqlComplianceLocation(new LocationReport("/sites/digitall/home", "8f1c",
                "Home", LocationKind.PAGE, "Page", List.of(GqlComplianceIssueTest.issue(null, IssueOrigin.PAGE),
                GqlComplianceIssueTest.issue(null, IssueOrigin.SHARED))));

        assertThat(location.getPath()).isEqualTo("/sites/digitall/home");
        assertThat(location.getUuid()).isEqualTo("8f1c");
        assertThat(location.getName()).isEqualTo("Home");
        assertThat(location.getKind()).isEqualTo(GqlLocationKind.PAGE);
        assertThat(location.getTypeLabel()).isEqualTo("Page");
        assertThat(location.getIssueCount()).isEqualTo(2);
        assertThat(location.getIssues()).extracting(GqlComplianceIssue::getOrigin)
                .containsExactly(GqlIssueOrigin.PAGE, GqlIssueOrigin.SHARED);
    }

    @ParameterizedTest
    @EnumSource(LocationKind.class)
    @DisplayName("every kind of the model has the value of the same name in the schema")
    void everyKind_hasItsValueInTheSchema(LocationKind kind) {
        GqlComplianceLocation location = new GqlComplianceLocation(new LocationReport("/sites/digitall/home", "8f1c",
                null, kind, null, List.of()));

        assertThat(location.getKind().name()).isEqualTo(kind.name());
        assertThat(location.getIssueCount()).isZero();
    }
}
