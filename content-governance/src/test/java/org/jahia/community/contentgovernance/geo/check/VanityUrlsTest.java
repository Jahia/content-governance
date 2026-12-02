package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The three vanity url findings of a site scan, read from the repository as the scan reads them, and the line
 * the drawer shows for one page.
 */
class VanityUrlsTest {

    private static final String SITE = "/sites/acme";
    private static final String ABOUT = "/sites/acme/home/about";

    private static FakeRepository.Node alias(FakeRepository repo, String target, String name, String url,
            String language, boolean active, boolean isDefault) {
        return repo.live(target + "/vanityUrlMapping/" + name, "jnt:vanityUrl")
                .prop("j:url", url).prop("jcr:language", language).prop("j:active", active).prop("j:default", isDefault);
    }

    @Test
    void aSiteWithNoAliasAgrees() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.live(ABOUT, "jnt:page");

            JSONObject out = VanityUrls.check(SITE, Map.of());

            assertThat(out.getString("sitePath")).isEqualTo(SITE);
            assertThat(out.getInt("total")).isZero();
            assertThat(out.getJSONArray("languages").toList()).containsExactly("en");
            assertThat(out.getBoolean("agrees")).isTrue();
            assertThat(out.getJSONArray("unresolvable").length()).isZero();
            assertThat(out.getJSONArray("duplicates").length()).isZero();
            assertThat(out.getJSONArray("canonical").length()).isZero();
        }
    }

    @Test
    void anAliasInALanguageTheSiteDoesNotServeIsUnresolvableAndNeverADuplicate() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "de", "zh_CN");
            repo.live(ABOUT, "jnt:page").prop("jcr:title", "About us");
            // de_DE on a site that serves de: the 404s of the test instance.
            alias(repo, ABOUT, "a", "/ueber-uns", "de_DE", true, false);
            alias(repo, ABOUT, "b", "/ueber", "de_DE", true, false);
            alias(repo, ABOUT, "c", "/guanyu", "zh_CN", true, true);

            JSONObject out = VanityUrls.check(SITE, Map.of());

            JSONArray unresolvable = out.getJSONArray("unresolvable");
            assertThat(unresolvable.length()).isEqualTo(2);
            JSONObject row = unresolvable.getJSONObject(0);
            assertThat(row.getString("url")).isEqualTo("/ueber-uns");
            assertThat(row.getString("jcrPath")).isEqualTo(ABOUT);
            assertThat(row.getString("title")).isEqualTo("About us");
            assertThat(row.getString("language")).isEqualTo("de_DE");
            assertThat(row.getString("detail")).isEqualTo("de_DE");
            // zh_CN is the site's own form of the language, so its alias resolves.
            assertThat(out.getJSONArray("duplicates").length()).isZero();
            assertThat(out.getInt("total")).isEqualTo(3);
            assertThat(out.getBoolean("agrees")).isFalse();
        }
    }

    @Test
    void twoLiveAddressesOfOnePageInOneLanguageAreADuplicateLoudestWithNoDefault() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en", "fr");
            repo.live(ABOUT, "jnt:page");
            alias(repo, ABOUT, "a", "/about", "en", true, true);
            alias(repo, ABOUT, "b", "/about-us", "en", true, false);
            String contact = "/sites/acme/home/contact";
            repo.live(contact, "jnt:page");
            alias(repo, contact, "a", "/contact", "fr", true, false);
            alias(repo, contact, "b", "/nous-joindre", "fr", true, false);

            JSONArray duplicates = VanityUrls.check(SITE, Map.of()).getJSONArray("duplicates");

            assertThat(duplicates.length()).isEqualTo(2);
            assertThat(duplicates.getJSONObject(0).getString("why")).isEqualTo("duplicate");
            assertThat(duplicates.getJSONObject(0).getString("detail")).isEqualTo("/about · /about-us");
            assertThat(duplicates.getJSONObject(0).getString("url")).isEqualTo("/about");
            assertThat(duplicates.getJSONObject(1).getString("why")).isEqualTo("noDefault");
            assertThat(duplicates.getJSONObject(1).getString("language")).isEqualTo("fr");
        }
    }

    @Test
    void anAliasSwitchedOffOrInAnotherLanguageIsNotASecondAddress() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en", "fr");
            repo.live(ABOUT, "jnt:page");
            alias(repo, ABOUT, "a", "/about", "en", true, true);
            alias(repo, ABOUT, "b", "/about-old", "en", false, false);
            alias(repo, ABOUT, "c", "/a-propos", "fr", true, true);

            JSONObject out = VanityUrls.check(SITE, Map.of());

            assertThat(out.getJSONArray("duplicates").length()).isZero();
            assertThat(out.getBoolean("agrees")).isTrue();
            assertThat(out.getInt("total")).isEqualTo(3);
        }
    }

    @Test
    void anAliasWithNoUrlPropertyIsNamedAfterItsNodeAndActiveByDefault() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.live(ABOUT, "jnt:page");
            repo.live(ABOUT + "/vanityUrlMapping/legacy", "jnt:vanityUrl").prop("jcr:language", "en");
            alias(repo, ABOUT, "b", "/about", "en", true, false);

            JSONArray duplicates = VanityUrls.check(SITE, null).getJSONArray("duplicates");

            assertThat(duplicates.length()).isEqualTo(1);
            assertThat(duplicates.getJSONObject(0).getString("detail")).isEqualTo("legacy · /about");
            assertThat(duplicates.getJSONObject(0).getString("title")).as("no jcr:title: the node name").isEqualTo("about");
        }
    }

    @Test
    void aFetchedPageWithAnAliasAndNoCanonicalIsReportedWithItsNumberOfAddresses() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.live(ABOUT, "jnt:page");
            alias(repo, ABOUT, "a", "/about", "en", true, true);
            alias(repo, ABOUT, "b", "/about-us", "en", true, false);
            Map<String, String> canonicals = new LinkedHashMap<>();
            canonicals.put("/about-us", "");

            JSONArray canonical = VanityUrls.check(SITE, canonicals).getJSONArray("canonical");

            assertThat(canonical.length()).isEqualTo(1);
            assertThat(canonical.getJSONObject(0).getString("why")).isEqualTo("missing");
            assertThat(canonical.getJSONObject(0).getString("detail")).isEqualTo("2");
        }
    }

    @Test
    void aCanonicalOnOneOfThePageAddressesIsFineAndOneElsewhereIsReported() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.live(ABOUT, "jnt:page");
            alias(repo, ABOUT, "a", "/about", "en", true, true);
            String contact = "/sites/acme/home/contact";
            repo.live(contact, "jnt:page");
            alias(repo, contact, "a", "/contact", "en", true, true);
            String news = "/sites/acme/home/news";
            repo.live(news, "jnt:page");
            alias(repo, news, "a", "/news", "en", true, true);
            Map<String, String> canonicals = new LinkedHashMap<>();
            // Host and scheme are not compared: the path is.
            canonicals.put("/about", "https://www.acme.com/about");
            canonicals.put("/contact", "https://www.acme.com/sites/acme/home/about.html");

            JSONObject out = VanityUrls.check(SITE, canonicals);

            JSONArray canonical = out.getJSONArray("canonical");
            assertThat(canonical.length()).isEqualTo(1);
            assertThat(canonical.getJSONObject(0).getString("why")).isEqualTo("elsewhere");
            assertThat(canonical.getJSONObject(0).getString("jcrPath")).isEqualTo(contact);
            assertThat(canonical.getJSONObject(0).getString("detail"))
                    .isEqualTo("https://www.acme.com/sites/acme/home/about.html");
            // /news was not fetched by the scan, so nothing is said about its canonical.
            assertThat(out.getBoolean("agrees")).isFalse();
        }
    }

    @Test
    void aSiteThatDeclaresNoLanguageIsReadAsEnglish() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.live(SITE, "jnt:virtualsite");
            repo.live(ABOUT, "jnt:page");
            alias(repo, ABOUT, "a", "/about", "en", true, true);
            alias(repo, ABOUT, "b", "/a-propos", "fr", true, true);

            JSONObject out = VanityUrls.check(SITE, Map.of());

            assertThat(out.getJSONArray("languages").toList()).containsExactly("en");
            assertThat(out.getJSONArray("unresolvable").getJSONObject(0).getString("url")).isEqualTo("/a-propos");
        }
    }

    @Test
    void noMoreThanTwoHundredRowsOfAFindingAreReported() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.live(ABOUT, "jnt:page");
            for (int i = 0; i < 205; i++) {
                alias(repo, ABOUT, "a" + i, "/x" + i, "xx", true, false);
            }

            JSONObject out = VanityUrls.check(SITE, Map.of());

            assertThat(out.getInt("total")).isEqualTo(205);
            assertThat(out.getJSONArray("unresolvable").length()).isEqualTo(200);
        }
    }

    @Test
    void findingForGivesTheFirstFindingOfThePageInTheDrawerLanguage() {
        JSONObject report = new JSONObject()
                .put("unresolvable", new JSONArray()
                        .put(new JSONObject().put("jcrPath", "/p1").put("language", "de_DE").put("detail", "de_DE")))
                .put("duplicates", new JSONArray()
                        .put(new JSONObject().put("jcrPath", "/p2").put("language", "fr").put("why", "noDefault")
                                .put("detail", "/a · /b")))
                .put("canonical", new JSONArray()
                        .put(new JSONObject().put("jcrPath", "/p2").put("language", "en").put("why", "missing")
                                .put("detail", "2")));

        // Unresolvable is about a language the site does not serve, so the drawer language does not filter it.
        JSONObject p1 = VanityUrls.findingFor(report, "/p1", "en");
        assertThat(p1.getString("kind")).isEqualTo("unresolvable");
        assertThat(p1.getString("detail")).isEqualTo("de_DE");

        JSONObject p2InEnglish = VanityUrls.findingFor(report, "/p2", "en");
        assertThat(p2InEnglish.getString("kind")).isEqualTo("canonical");
        assertThat(p2InEnglish.getString("why")).isEqualTo("missing");
        assertThat(VanityUrls.findingFor(report, "/p2", "fr").getString("kind")).isEqualTo("duplicates");
        assertThat(VanityUrls.findingFor(report, "/p2", null).getString("kind")).isEqualTo("duplicates");

        assertThat(VanityUrls.findingFor(report, "/p3", "en")).isNull();
        assertThat(VanityUrls.findingFor(null, "/p1", "en")).isNull();
        assertThat(VanityUrls.findingFor(report, null, "en")).isNull();
        assertThat(VanityUrls.findingFor(new JSONObject(), "/p1", "en")).isNull();
    }
}
