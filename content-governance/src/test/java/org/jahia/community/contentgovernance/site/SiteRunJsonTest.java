package org.jahia.community.contentgovernance.site;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SiteRunJsonTest {

    @Test
    @DisplayName("the store reads back the results that it wrote, with their values and findings")
    void roundTrip_keepsEveryField() throws JsonProcessingException {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("status", 404);
        values.put("missing", null);
        List<CheckResult> results = List.of(
                new CheckResult("geo.llmsPresent", false, values, List.of(
                        new Finding("geo.llmsPresent", "minor", "404", "https://www.acme.com/llms.txt", null,
                                Map.of("hosts", List.of("www.acme.com"))))),
                new CheckResult("geo.robotsPresent", true, Map.of(), List.of()));

        assertThat(SiteRunJson.read(SiteRunJson.write(results))).isEqualTo(results);
    }

    @Test
    @DisplayName("a row with no rule id is left out, and a finding with no rule id takes the id of its result")
    void partialRows_areRepaired() throws JsonProcessingException {
        String json = "[{\"passed\": true}, {\"ruleId\": \"geo.llmsPresent\", \"findings\": [{\"text\": \"404\"}]}]";

        assertThat(SiteRunJson.read(json)).containsExactly(new CheckResult("geo.llmsPresent", false, Map.of(),
                List.of(new Finding("geo.llmsPresent", null, "404", null))));
    }

    @Test
    @DisplayName("a text that is no JSON array is refused")
    void noArray_isRefused() {
        assertThatThrownBy(() -> SiteRunJson.read("{\"ruleId\": \"geo.llmsPresent\"}")).isInstanceOf(JsonProcessingException.class);
    }
}
