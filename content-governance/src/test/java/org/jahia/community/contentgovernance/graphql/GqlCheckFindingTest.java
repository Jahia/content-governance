package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.modules.graphql.provider.dxm.DataFetchingException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A finding as a client reads it: its place, and the values that the check measured as a JSON object. */
class GqlCheckFindingTest {

    @Test
    @DisplayName("a finding gives its place in the content, and its values as JSON in their order")
    void finding_givesItsPlaceAndValues() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("start", 4);
        values.put("term", "click here");
        GqlCheckFinding finding = new GqlCheckFinding(new Finding("compliance.click-here", "minor", "click here",
                "Now click here", "main > p", values, "8f1c", "text"));

        assertThat(finding.getRuleId()).isEqualTo("compliance.click-here");
        assertThat(finding.getSeverity()).isEqualTo("minor");
        assertThat(finding.getText()).isEqualTo("click here");
        assertThat(finding.getContext()).isEqualTo("Now click here");
        assertThat(finding.getLocator()).isEqualTo("main > p");
        assertThat(finding.getContentId()).isEqualTo("8f1c");
        assertThat(finding.getProperty()).isEqualTo("text");
        assertThat(finding.getValues()).isEqualTo("{\"start\":4,\"term\":\"click here\"}");
    }

    @Test
    @DisplayName("a finding that measured nothing gives {}")
    void finding_withNoValues() {
        assertThat(new GqlCheckFinding(new Finding("seo.title", "serious", "Home", null, null, Map.of(), null, null))
                .getValues()).isEqualTo("{}");
    }

    @Test
    @DisplayName("a value that JSON cannot write names the rule, so the client knows which check sent it")
    void finding_withAValueThatJsonCannotWrite() {
        GqlCheckFinding finding = new GqlCheckFinding(new Finding("acme.tone", "minor", "Hey", null, null,
                Map.of("engine", new Object()), null, null));

        assertThatThrownBy(finding::getValues).isInstanceOf(DataFetchingException.class)
                .hasMessage("The values of a finding of the rule acme.tone could not be written");
    }
}
