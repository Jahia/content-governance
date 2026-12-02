package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.modules.graphql.provider.dxm.DataFetchingException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The result of a rule as a client reads it: passed or failed, its values as JSON, and its findings. */
class GqlCheckResultTest {

    @Test
    @DisplayName("a failed result gives its values as JSON and each of its findings")
    void failedResult_givesItsValuesAndFindings() {
        GqlCheckResult result = new GqlCheckResult(new CheckResult("seo.title", false, Map.of("length", 92),
                List.of(new Finding("seo.title", "serious", "Annual report of the year", null, "head > title",
                        Map.of(), null, null))));

        assertThat(result.getRuleId()).isEqualTo("seo.title");
        assertThat(result.getPassed()).isFalse();
        assertThat(result.getValues()).isEqualTo("{\"length\":92}");
        assertThat(result.getFindings()).extracting(GqlCheckFinding::getLocator).containsExactly("head > title");
    }

    @Test
    @DisplayName("a passed result that measured nothing gives {} and no finding")
    void passedResult() {
        GqlCheckResult result = new GqlCheckResult(new CheckResult("readability.statistics", true, Map.of(), List.of()));

        assertThat(result.getPassed()).isTrue();
        assertThat(result.getValues()).isEqualTo("{}");
        assertThat(result.getFindings()).isEmpty();
    }

    @Test
    @DisplayName("a value that JSON cannot write names the rule")
    void resultWithAValueThatJsonCannotWrite() {
        GqlCheckResult result = new GqlCheckResult(new CheckResult("acme.tone", true, Map.of("engine", new Object()),
                List.of()));

        assertThatThrownBy(result::getValues).isInstanceOf(DataFetchingException.class)
                .hasMessage("The values of the rule acme.tone could not be written");
    }
}
