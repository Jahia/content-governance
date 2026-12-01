package org.jahia.pm.modules.contentgovernance.headings;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class HeadingsTest {

    private static List<HeadingRule> rules(String html, boolean wholePage) {
        return Headings.check(Jsoup.parse(html), wholePage).stream().map(Headings.Found::rule).toList();
    }

    @Test
    @DisplayName("a page with one h1 and levels that follow each other has no finding")
    void acceptsAnOrderedOutline() {
        assertThat(rules("<h1>Title</h1><h2>Part</h2><h3>Detail</h3><h2>Next part</h2>", true)).isEmpty();
    }

    @Test
    @DisplayName("each heading that breaks a rule is a finding, in the order of the headings")
    void findsEachDefect() {
        String html = "<h1>One</h1><h1>Two</h1><h4>Skipped</h4><h5></h5><h2><img src='logo.png' alt='Acme'></h2>";

        assertThat(Headings.check(Jsoup.parse(html), true))
                .extracting(Headings.Found::rule, Headings.Found::element)
                .containsExactly(tuple(HeadingRule.LEVEL_SKIPPED, "<h4></h4>"), tuple(HeadingRule.EMPTY, "<h5></h5>"),
                        tuple(HeadingRule.H1_MULTIPLE, "<h1></h1>"));
    }

    @Test
    @DisplayName("a page whose headings hold no h1 gets a finding on its first heading")
    void findsAMissingH1() {
        List<Headings.Found> found = Headings.check(Jsoup.parse("<main><h2 id='intro'>Intro</h2><h3>More</h3></main>"), true);

        assertThat(found).extracting(Headings.Found::rule, Headings.Found::locator)
                .containsExactly(tuple(HeadingRule.H1_MISSING, "#intro"));
        assertThat(rules("<p>No heading at all</p>", true)).as("a page with no heading breaks no rule of the headings")
                .isEmpty();
    }

    @Test
    @DisplayName("a content item gets the rules of one item only: a skipped level inside it is still a defect")
    void checksAnItemWithTheRulesOfOneItemOnly() {
        assertThat(rules("<div><h2>News</h2><h4>Detail</h4><h1>A</h1><h1>B</h1></div>", false))
                .containsExactly(HeadingRule.LEVEL_SKIPPED);
    }

    @Test
    @DisplayName("one run gives at most 50 findings, and cuts a long tag at 160 characters")
    void listsAtMostTheMaximumNumberOfFindings() {
        String longClass = "x".repeat(200);
        List<Headings.Found> found = Headings.check(Jsoup.parse("<h1>T</h1>"
                + ("<h3 class='" + longClass + "'></h3>").repeat(80)), true);

        assertThat(found).hasSize(Headings.MAX_FINDINGS);
        assertThat(found.get(0).element()).hasSize(161).endsWith("…");
    }

    @Test
    @DisplayName("each rule names its WCAG criterion and what it reads")
    void namesTheCriterionAndTheScopeOfEachRule() {
        assertThat(HeadingRule.LEVEL_SKIPPED.wcag()).isEqualTo("1.3.1");
        assertThat(HeadingRule.EMPTY.wcag()).isEqualTo("2.4.6");
        assertThat(HeadingRule.H1_MISSING.scope()).isEqualTo("page");
        assertThat(HeadingRule.LEVEL_SKIPPED.scope()).isEqualTo("item");
    }
}
