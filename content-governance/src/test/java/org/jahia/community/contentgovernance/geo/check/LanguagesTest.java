package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Readiness one language at a time: coverage from the repository, the score from the last scan of each
 * language, and the rule that a language nobody scanned is unmeasured, never zero.
 */
class LanguagesTest {

    private static final String SITE = "/sites/acme";

    /** An item of {@code workspace} that exists in each of {@code languages}. */
    private static void item(FakeRepository repo, String workspace, String path, String type, String... languages) {
        repo.add(workspace, path, type);
        for (String l : languages) {
            repo.add(workspace, path + "/j:translation_" + l, "jnt:translation");
        }
    }

    private static void scanned(FakeRepository repo, String language, int percent, int pages) {
        repo.edit(SITE + "/geo-readiness/" + language, "nt:unstructured")
                .prop("geoAggregate", new JSONObject().put("percent", percent).put("scored", pages).toString())
                .prop("geoFinishedAt", FakeRepository.daysAgo(1));
    }

    @Test
    void coverageCountsEachItemOnceAndScoresComeFromTheLastScanOfEachLanguage() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en", "fr", "zh_CN");
            String home = SITE + "/home";
            item(repo, FakeRepository.DEFAULT, home, "jnt:page", "en", "fr", "zh_CN");
            item(repo, FakeRepository.DEFAULT, home + "/about", "jnt:page", "en", "fr");
            item(repo, FakeRepository.DEFAULT, home + "/news", "jnt:page", "en");
            // A page that is also a main resource is one item, not two.
            repo.get(FakeRepository.DEFAULT, home + "/news").mixin("jmix:mainResource");
            item(repo, FakeRepository.DEFAULT, SITE + "/contents/article", "jmix:mainResource", "en", "de");
            item(repo, FakeRepository.LIVE, home, "jnt:page", "en", "fr");
            item(repo, FakeRepository.LIVE, home + "/about", "jnt:page", "en");
            scanned(repo, "en", 82, 3);
            scanned(repo, "fr", 61, 1);

            JSONObject out = Languages.check(SITE);

            assertThat(out.getJSONArray("languages").toList()).containsExactly("en", "fr", "zh_CN");
            assertThat(out.getInt("total")).isEqualTo(4);
            JSONArray rows = out.getJSONArray("rows");
            JSONObject en = rows.getJSONObject(0);
            assertThat(en.getString("language")).isEqualTo("en");
            assertThat(en.getInt("translated")).isEqualTo(4);
            assertThat(en.getInt("published")).isEqualTo(2);
            assertThat(en.getInt("missing")).isZero();
            assertThat(en.getInt("coverage")).isEqualTo(100);
            assertThat(en.getBoolean("scored")).isTrue();
            assertThat(en.getInt("percent")).isEqualTo(82);
            assertThat(en.getInt("pagesScored")).isEqualTo(3);
            assertThat(en.getString("scannedAt")).isNotEmpty();

            JSONObject fr = rows.getJSONObject(1);
            assertThat(fr.getInt("translated")).isEqualTo(2);
            assertThat(fr.getInt("published")).isEqualTo(1);
            assertThat(fr.getInt("missing")).isEqualTo(2);
            assertThat(fr.getInt("coverage")).isEqualTo(50);

            // zh_CN is the Jahia form of the language: the translation node of the home page counts for it.
            JSONObject zh = rows.getJSONObject(2);
            assertThat(zh.getInt("translated")).isEqualTo(1);
            assertThat(zh.getInt("coverage")).isEqualTo(25);
            assertThat(zh.getBoolean("scored")).isFalse();
            assertThat(zh.has("percent")).as("unmeasured, never zero").isFalse();

            assertThat(out.getInt("measured")).isEqualTo(2);
            assertThat(out.getInt("unmeasured")).isEqualTo(1);
            assertThat(out.getInt("spread")).isEqualTo(21);
        }
    }

    @Test
    void oneMeasuredLanguageHasNoSpread() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en", "fr");
            item(repo, FakeRepository.DEFAULT, SITE + "/home", "jnt:page", "en", "fr");
            scanned(repo, "en", 70, 1);

            JSONObject out = Languages.check(SITE);

            assertThat(out.getInt("measured")).isEqualTo(1);
            assertThat(out.getInt("unmeasured")).isEqualTo(1);
            assertThat(out.has("spread")).as("one language says nothing about the others").isFalse();
        }
    }

    @Test
    void aRunThatNeverWroteAnAggregateLeavesTheLanguageUnmeasured() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.edit(SITE + "/geo-readiness/en", "nt:unstructured").prop("geoStatus", "failed")
                    .prop("geoAggregate", new JSONObject().put("scored", 0).toString());

            JSONObject out = Languages.check(SITE);

            assertThat(out.getJSONArray("rows").getJSONObject(0).getBoolean("scored")).isFalse();
            assertThat(out.getInt("unmeasured")).isEqualTo(1);
        }
    }

    @Test
    void anEmptySiteHasNoCoverageRatherThanADivisionByZero() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            JSONObject out = Languages.check(SITE);

            assertThat(out.getInt("total")).isZero();
            JSONObject en = out.getJSONArray("rows").getJSONObject(0);
            assertThat(en.getInt("coverage")).isZero();
            assertThat(en.getInt("missing")).isZero();
            assertThat(out.getInt("measured")).isZero();
        }
    }

    @Test
    void forNodeTellsTheAuthorWhichLanguagesAreMissingAndWhichAreNotPublished() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en", "fr", "zh_CN");
            String about = SITE + "/home/about";
            item(repo, FakeRepository.DEFAULT, about, "jnt:page", "en", "fr");
            item(repo, FakeRepository.LIVE, about, "jnt:page", "en");

            JSONObject out = Languages.forNode(SITE, about);

            assertThat(out.getJSONArray("languages").toList()).containsExactly("en", "fr", "zh_CN");
            assertThat(out.getJSONArray("published").toList()).containsExactly("en");
            assertThat(out.getJSONArray("missing").toList()).containsExactly("zh_CN");
            assertThat(out.getJSONArray("notPublished").toList()).containsExactly("fr");
        }
    }

    @Test
    void aNodeThatWasNeverPublishedHasNoPublishedLanguage() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            String draft = SITE + "/home/draft";
            item(repo, FakeRepository.DEFAULT, draft, "jnt:page", "en");

            JSONObject out = Languages.forNode(SITE, draft);

            assertThat(out.getJSONArray("published").length()).isZero();
            assertThat(out.getJSONArray("notPublished").toList()).containsExactly("en");
            assertThat(out.getJSONArray("missing").length()).isZero();
        }
    }
}
