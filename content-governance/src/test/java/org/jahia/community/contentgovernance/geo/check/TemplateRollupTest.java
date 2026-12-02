package org.jahia.community.contentgovernance.geo.check;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Blaming a template is statistical and cautious: a wrong accusation costs the report its credibility, so the
 * thresholds are pinned here.
 */
class TemplateRollupTest {

    private static JSONArray failed(String... checks) {
        return new JSONArray(checks);
    }

    @ParameterizedTest(name = "{0} pages, {1} failing -> {2}")
    @CsvSource({
        "2,   2,   false",
        "3,   3,   true",
        "3,   2,   false",
        "10,  9,   true",
        "10,  8,   false",
        "400, 360, true",
        "400, 359, false",
        "0,   0,   false"
    })
    void aCheckIsTheTemplateFaultOnNinetyPercentOfAtLeastThreePages(int pages, int failing, boolean wide) {
        assertThat(TemplateRollup.isTemplateWide(pages, failing)).isEqualTo(wide);
    }

    @Test
    void templatesAreRankedByPagesAndTheirChecksSplitBetweenTemplateAndPages() {
        TemplateRollup.Accumulator acc = new TemplateRollup.Accumulator();
        acc.add("article", failed("noCanonical", "thinContent"));
        acc.add("article", failed("noCanonical"));
        acc.add(" article ", failed("noCanonical"));
        acc.add("home", failed());
        acc.add("", failed("noTitle"));
        acc.add(null, failed());
        acc.add("  ", failed());

        JSONArray out = acc.toJson();

        assertThat(out.length()).isEqualTo(3);
        JSONObject article = out.getJSONObject(0);
        assertThat(article.getString("template")).isEqualTo("article");
        assertThat(article.getInt("pages")).isEqualTo(3);
        assertThat(article.getJSONArray("fromTemplate").getJSONObject(0).getString("check")).isEqualTo("noCanonical");
        assertThat(article.getJSONArray("fromTemplate").getJSONObject(0).getInt("pages")).isEqualTo(3);
        assertThat(article.getJSONArray("fromPages").getJSONObject(0).getString("check")).isEqualTo("thinContent");
        // Pages with no template are grouped under null, never under an empty name.
        JSONObject none = out.getJSONObject(1);
        assertThat(none.isNull("template")).isTrue();
        assertThat(none.getInt("pages")).isEqualTo(3);
        assertThat(none.getJSONArray("fromTemplate").length()).as("1 of 3 is an author, not a template").isZero();
        assertThat(none.getJSONArray("fromPages").getJSONObject(0).getString("check")).isEqualTo("noTitle");
        JSONObject home = out.getJSONObject(2);
        assertThat(home.getJSONArray("fromTemplate").length()).isZero();
        assertThat(home.getJSONArray("fromPages").length()).isZero();
    }

    @Test
    void forPageNamesTheFailedChecksOfThisPageThatItsTemplateIsAnswerableFor() {
        TemplateRollup.Accumulator acc = new TemplateRollup.Accumulator();
        for (int i = 0; i < 4; i++) {
            acc.add("article", failed("noCanonical", "noLlms"));
        }
        JSONObject aggregate = new JSONObject().put("templates", acc.toJson());

        JSONObject out = TemplateRollup.forPage(aggregate, "article", failed("noCanonical", "thinContent"));

        assertThat(out.getString("template")).isEqualTo("article");
        assertThat(out.getInt("pages")).isEqualTo(4);
        assertThat(out.getJSONArray("sharedChecks").toList()).containsExactly("noCanonical");
    }

    @Test
    void forPageSaysNothingWithoutAScanATemplateOrAKnownTemplate() {
        JSONObject aggregate = new JSONObject().put("templates", new JSONArray()
                .put(new JSONObject().put("template", "article").put("pages", 4)));

        assertThat(TemplateRollup.forPage(null, "article", failed()).length()).isZero();
        assertThat(TemplateRollup.forPage(aggregate, null, failed()).length()).isZero();
        assertThat(TemplateRollup.forPage(aggregate, " ", failed()).length()).isZero();
        assertThat(TemplateRollup.forPage(aggregate, "article", null).length()).isZero();
        assertThat(TemplateRollup.forPage(new JSONObject(), "article", failed()).length()).isZero();
        assertThat(TemplateRollup.forPage(aggregate, "home", failed()).length()).isZero();
        // A template with no roll-up yet still says how many pages it renders.
        JSONObject article = TemplateRollup.forPage(aggregate, "article", failed("x"));
        assertThat(article.getInt("pages")).isEqualTo(4);
        assertThat(article.getJSONArray("sharedChecks").length()).isZero();
    }
}
