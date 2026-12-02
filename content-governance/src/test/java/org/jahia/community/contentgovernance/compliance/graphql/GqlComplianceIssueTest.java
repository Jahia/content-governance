package org.jahia.community.contentgovernance.compliance.graphql;

import org.jahia.community.contentgovernance.compliance.model.ComplianceIssue;
import org.jahia.community.contentgovernance.compliance.model.IssueOrigin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/** One issue of a compliance scan as the drawer and the dashboard read it. */
class GqlComplianceIssueTest {

    static ComplianceIssue issue(String folder, IssueOrigin origin) {
        return new ComplianceIssue("/sites/digitall/home/main/text", "8f1c", "Intro", "Rich text", "text", "Text",
                "compliance.click-here", "minor", "click here", "Click here", "Now ", " to read", "Name the target",
                "read the report", folder, origin, origin == IssueOrigin.PAGE ? null : "/sites/digitall/home/main/ref");
    }

    @Test
    @DisplayName("an issue gives the content, the rule and the text around the match")
    void issue_givesItsFields() {
        GqlComplianceIssue issue = new GqlComplianceIssue(issue("/sites/digitall/contents/legal", IssueOrigin.REFERENCE));

        assertThat(issue.getNodePath()).isEqualTo("/sites/digitall/home/main/text");
        assertThat(issue.getNodeUuid()).isEqualTo("8f1c");
        assertThat(issue.getNodeName()).isEqualTo("Intro");
        assertThat(issue.getNodeType()).isEqualTo("Rich text");
        assertThat(issue.getPropertyName()).isEqualTo("text");
        assertThat(issue.getPropertyLabel()).isEqualTo("Text");
        assertThat(issue.getRuleId()).isEqualTo("compliance.click-here");
        assertThat(issue.getSeverity()).isEqualTo("minor");
        assertThat(issue.getTerm()).isEqualTo("click here");
        assertThat(issue.getMatchedText()).isEqualTo("Click here");
        assertThat(issue.getBefore()).isEqualTo("Now ");
        assertThat(issue.getAfter()).isEqualTo(" to read");
        assertThat(issue.getReason()).isEqualTo("Name the target");
        assertThat(issue.getAlternative()).isEqualTo("read the report");
        assertThat(issue.getFolder()).isEqualTo("/sites/digitall/contents/legal");
        assertThat(issue.getGlossaryPath()).isEqualTo("/sites/digitall/contents/legal");
        assertThat(issue.getOrigin()).isEqualTo(GqlIssueOrigin.REFERENCE);
        assertThat(issue.getOriginPath()).isEqualTo("/sites/digitall/home/main/ref");
    }

    @Test
    @DisplayName("a rule with no folder gives an empty glossary path, which the clients of version 1 read as a string")
    void issueOfARuleWithNoFolder() {
        GqlComplianceIssue issue = new GqlComplianceIssue(issue(null, IssueOrigin.PAGE));

        assertThat(issue.getFolder()).isNull();
        assertThat(issue.getGlossaryPath()).isEmpty();
        assertThat(issue.getOriginPath()).isNull();
    }

    @ParameterizedTest
    @EnumSource(IssueOrigin.class)
    @DisplayName("every origin of the model has the value of the same name in the schema")
    void everyOrigin_hasItsValueInTheSchema(IssueOrigin origin) {
        assertThat(new GqlComplianceIssue(issue(null, origin)).getOrigin().name()).isEqualTo(origin.name());
    }
}
