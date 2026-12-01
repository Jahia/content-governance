package org.jahia.pm.modules.contentgovernance.headings;

import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.ContentCheck;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.check.spi.Rule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class HeadingChecksTest {

    private static final String PAGE = "<html><body><h2 id='a'>Intro</h2><h4 id='b'>Detail</h4></body></html>";

    /** A rule of the site, as Content Governance gives it to a check. */
    private record SiteRule(String id, String severity) implements Rule {
        @Override
        public String evaluator() {
            return id;
        }

        @Override
        public boolean blocking() {
            return false;
        }

        @Override
        public String advice() {
            return null;
        }

        @Override
        public String unit() {
            return null;
        }

        @Override
        public Double minimum() {
            return null;
        }

        @Override
        public Double maximum() {
            return null;
        }

        @Override
        public Object value(String property) {
            return null;
        }
    }

    private static List<Finding> check(HeadingRule headingRule, CheckInput input) {
        return new HeadingChecks.Check(headingRule).check(input, new SiteRule(headingRule.id(), "serious"));
    }

    @Test
    @DisplayName("a finding carries the id and the severity of the rule of the site, the heading, its selector, its WCAG criterion and its scope")
    void check_givesTheFindingsOfItsRule() {
        List<Finding> found = check(HeadingRule.LEVEL_SKIPPED, CheckInput.page("/sites/digitall/home", "en", PAGE));

        assertThat(found).containsExactly(new Finding("html.headingLevelSkipped", "serious", "<h4 id=\"b\"></h4>", null,
                "#b", Map.of(Finding.WCAG, "1.3.1", Finding.SCOPE, "item")));
        assertThat(check(HeadingRule.H1_MISSING, CheckInput.page("/sites/digitall/home", "en", PAGE)))
                .extracting(Finding::locator).containsExactly("#a");
        assertThat(new HeadingChecks.Check(HeadingRule.EMPTY).scopes()).containsExactly(ContentCheck.Scope.PAGE);
    }

    @Test
    @DisplayName("a rendered content item gets no rule of the whole page")
    void check_ofARenderedItem_skipsTheRulesOfAPage() {
        CheckInput item = CheckInput.page("/sites/digitall/home/main/intro", "en", PAGE)
                .withFact(CheckInput.RENDERED_ITEM, true);

        assertThat(check(HeadingRule.H1_MISSING, item)).isEmpty();
        assertThat(check(HeadingRule.LEVEL_SKIPPED, item)).hasSize(1);
    }

    @Test
    @DisplayName("the checks of one input share one parse of its HTML")
    void checks_shareOneParse() {
        CheckInput input = CheckInput.page("/sites/digitall/home", "en", PAGE);
        check(HeadingRule.LEVEL_SKIPPED, input);

        HeadingChecks.AllFound shared = input.shared("content-governance-heading-levels:found", HeadingChecks.AllFound.class,
                () -> {
                    throw new AssertionError("parsed twice");
                });
        assertThat(shared.findings()).hasSize(2);
    }

    @Test
    @DisplayName("each rule is a rule that the module ships, whose evaluator is the id of its check")
    void eachRule_isShipped() throws IOException {
        for (HeadingRule rule : HeadingRule.values()) {
            try (InputStream file = HeadingChecksTest.class.getResourceAsStream("/content-rules/" + rule.id() + ".md")) {
                assertThat(file).as(rule.id()).isNotNull();
                String text = new String(file.readAllBytes(), StandardCharsets.UTF_8);
                assertThat(text).contains("id: " + rule.id() + "\n", "evaluator: " + rule.id() + "\n",
                        "subdomain: accessibility\n");
            }
        }
    }
}
