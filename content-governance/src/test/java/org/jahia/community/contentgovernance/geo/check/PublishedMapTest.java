package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Everything a visitor can reach, keyed by its public path: the base of the sitemap comparison, the link graph,
 * the freshness report and the llms.txt check.
 */
class PublishedMapTest {

    private static final String SITE = "/sites/acme";
    private static final String BASE = "https://acme.example";

    @Test
    void everyLanguageIsReadAsGuestAndEachItemOnce() throws Exception {
        try (FakeRepository repo = new FakeRepository().withGuestSessions().withPublicUrls()) {
            repo.site("acme", "en", "zh_CN");
            Calendar modified = FakeRepository.daysAgo(3);
            repo.live(SITE + "/home", "jnt:page").prop("jcr:title", "Home").prop("jcr:lastModified", modified)
                    .url("/home.html");
            // A page that is also a main resource is one entry, not two.
            repo.live(SITE + "/home/news", "jnt:page").mixin("jmix:mainResource", "jmix:noindex").url("/news.html");
            repo.live(SITE + "/contents/article", "jnt:article").mixin("jmix:mainResource", "jseomix:noIndex")
                    .url("/article.html");
            repo.live(SITE + "/home/members", "jnt:page").url("/members.html");
            repo.hideFromGuest(SITE + "/home/members");

            Map<String, PublishedMap.Entry> map = PublishedMap.forSite(SITE, BASE);

            assertThat(map).containsOnlyKeys("/home.html", "/news.html", "/article.html");
            PublishedMap.Entry home = map.get("/home.html");
            assertThat(home.jcrPath).isEqualTo(SITE + "/home");
            assertThat(home.title).isEqualTo("Home");
            assertThat(home.modifiedAt).isEqualTo(modified.getTimeInMillis());
            assertThat(home.modifiedOn).isEqualTo(String.format("%1$tY-%1$tm-%1$td", modified));
            assertThat(home.nodeType).isEqualTo("jnt:page");
            assertThat(home.page).isTrue();
            assertThat(home.noindex).isFalse();
            PublishedMap.Entry article = map.get("/article.html");
            assertThat(article.page).isFalse();
            assertThat(article.noindex).as("the robots module's mixin counts too").isTrue();
            assertThat(article.title).as("no jcr:title: the node name").isEqualTo("article");
            assertThat(article.modifiedAt).isEqualTo(-1L);
            assertThat(article.modifiedOn).isNull();
            assertThat(map.get("/news.html").noindex).isTrue();
            // The same url in two languages is one key: the last language read wins it.
            assertThat(home.language).isEqualTo("zh_CN");
            // Each language in its own guest session, in the locale of the Jahia form of the language.
            assertThat(repo.sessions()).contains("live/en/guest", "live/zh_CN/guest");
        }
    }

    @Test
    void anItemWithNoPublicUrlIsSkippedRatherThanFailingTheMap() throws Exception {
        try (FakeRepository repo = new FakeRepository().withGuestSessions().withPublicUrls()) {
            repo.site("acme", "en");
            repo.live(SITE + "/home", "jnt:page").url("/home.html");
            repo.live(SITE + "/home/broken", "jnt:page").noUrl();
            repo.live(SITE + "/home/after", "jnt:page").url("/after.html");

            assertThat(PublishedMap.forSite(SITE, BASE)).containsOnlyKeys("/home.html", "/after.html");
        }
    }

    @Test
    void theHomePageIsTheOneTheSiteNames() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en").home(SITE + "/home");
            repo.live(SITE + "/home", "jnt:page");

            assertThat(PublishedMap.homePath(SITE)).isEqualTo(SITE + "/home");
        }
    }

    @Test
    void aSiteWithNoHomeOrNotInLiveHasAnEmptyHomePath() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            assertThat(PublishedMap.homePath(SITE)).isEmpty();
            assertThat(PublishedMap.homePath("/sites/gone")).isEmpty();
        }
    }

    @Test
    void theLanguagesAreTheSiteOwnAndEnglishWhenItDeclaresNone() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "fr", "zh_CN");
            repo.live("/sites/bare", "jnt:virtualsite");

            assertThat(PublishedMap.languagesOf(SITE)).containsExactly("fr", "zh_CN");
            assertThat(PublishedMap.languagesOf("/sites/bare")).containsExactly("en");
        }
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "https://acme.example/news.html,        /news.html",
        "'  https://acme.example/a/b?x=1  ',    /a/b",
        "https://acme.example,                  /",
        "/relative/path.html,                   /relative/path.html",
        "not a url,                             not a url"
    })
    void pathOfComparesOnThePathOnly(String url, String path) {
        assertThat(PublishedMap.pathOf(url)).isEqualTo(path);
    }

    @ParameterizedTest(name = "{1} -> {2}")
    @CsvSource({
        "/sites/acme, /sites/acme/home/news/one, home",
        "/sites/acme, /sites/acme/contents,      contents",
        "/sites/acme, /sites/acme,               /",
        "/sites/acme, /sites/other/home,         sites"
    })
    void sectionOfIsTheFirstSegmentUnderTheSite(String site, String path, String section) {
        assertThat(PublishedMap.sectionOf(site, path)).isEqualTo(section);
    }

    @Test
    void movedFromFindsTheNodeOfAnOldAddressThatIsPublishedElsewhereToday() {
        Map<String, PublishedMap.Entry> published = new LinkedHashMap<>();
        PublishedMap.Entry about = new PublishedMap.Entry(SITE + "/home/about", "About", null, -1, "jnt:page",
                false, true, "en");
        published.put("/about-us", about);

        assertThat(PublishedMap.movedFrom(published, SITE, "/home/about.html")).isSameAs(about);
        // A language prefix is part of the address, not of the node path, zh_CN included.
        assertThat(PublishedMap.movedFrom(published, SITE, "/fr/home/about.html")).isSameAs(about);
        assertThat(PublishedMap.movedFrom(published, SITE, "/zh_CN/home/about.html")).isSameAs(about);
        // Still published at that address: nothing moved.
        assertThat(PublishedMap.movedFrom(published, SITE, "/about-us")).isNull();
        assertThat(PublishedMap.movedFrom(published, SITE, "/home/contact.html")).isNull();
        assertThat(PublishedMap.movedFrom(null, SITE, "/home/about.html")).isNull();
        assertThat(PublishedMap.movedFrom(published, SITE, null)).isNull();
    }
}
