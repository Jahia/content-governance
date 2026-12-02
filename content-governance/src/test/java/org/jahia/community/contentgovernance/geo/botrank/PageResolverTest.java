package org.jahia.community.contentgovernance.geo.botrank;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Which page of the site a URL that BotRank says was cited is: by its published address, by a vanity url, by
 * its render path, or by a mapping an administrator made. A URL that resolves to nothing is listed as unmatched.
 */
class PageResolverTest {

    private static final String SITE = "/sites/demo";

    private static PageResolver build(JSONObject mappings) throws Exception {
        return PageResolver.build(SITE, "https://example.com", mappings);
    }

    @Test
    void aPublishedAddressAVanityUrlAndARenderPathAllResolve() throws Exception {
        try (FakeRepository repo = new FakeRepository().withGuestSessions().withPublicUrls()) {
            repo.site("demo", "fr");
            repo.live(SITE + "/home", "jnt:page").url("/fr/home.html");
            repo.live(SITE + "/home/news", "jnt:page").url("/fr/home/news.html");
            repo.live(SITE + "/home/habitation", "jnt:page");
            repo.live(SITE + "/home/habitation/vanityUrlMapping/a", "jnt:vanityUrl")
                    .prop("j:url", "/assurance-habitation/").prop("jcr:language", "fr");
            // A vanity node with no language cannot say which page language it is: it is left out.
            repo.live(SITE + "/home/habitation/vanityUrlMapping/b", "jnt:vanityUrl").prop("j:url", "/maison");

            PageResolver r = build(new JSONObject());

            PageResolver.Target home = r.resolve("https://example.com/fr/home.html");
            assertThat(home.key()).isEqualTo(SITE + "/home@fr");
            assertThat(home.via).isEqualTo("published");
            PageResolver.Target vanity = r.resolve("https://www.example.com/assurance-habitation");
            assertThat(vanity.key()).isEqualTo(SITE + "/home/habitation@fr");
            assertThat(vanity.via).isEqualTo("vanity");
            assertThat(r.resolve("https://example.com/maison")).isNull();
            // A render path names its node and its language, zh_CN included.
            PageResolver.Target render = r.resolve("https://example.com/cms/render/live/zh_CN/sites/demo/home/about.html");
            assertThat(render.key()).isEqualTo(SITE + "/home/about@zh_CN");
            assertThat(render.via).isEqualTo("path");
            // With no language in the path, the language the node is published in.
            assertThat(r.resolve("https://example.com/sites/demo/home/news.html").key()).isEqualTo(SITE + "/home/news@fr");
            assertThat(r.resolve("https://example.com/sites/demo/home/unknown.html")).isNull();
            // Another site's page is never this site's.
            assertThat(r.resolve("https://example.com/fr/sites/other/home.html")).isNull();
        }
    }

    @Test
    void aMappingWinsOverTheAddressAndAQueryResolvesOnlyThroughOne() throws Exception {
        try (FakeRepository repo = new FakeRepository().withGuestSessions().withPublicUrls()) {
            repo.site("demo", "fr");
            repo.live(SITE + "/home", "jnt:page").url("/fr/home.html");
            JSONObject mappings = new JSONObject()
                    .put(CitedUrls.key("https://example.com/fr/home.html"), SITE + "/home/about@fr")
                    .put(CitedUrls.key("https://example.com/search?q=1"), SITE + "/home/search@fr")
                    .put(CitedUrls.key("https://example.com/broken"), "no language");

            PageResolver r = build(mappings);

            assertThat(r.resolve("https://example.com/fr/home.html").via).isEqualTo("mapping");
            assertThat(r.resolve("https://example.com/fr/home.html").jcrPath).isEqualTo(SITE + "/home/about");
            assertThat(r.resolve("https://example.com/search?q=1").key()).isEqualTo(SITE + "/home/search@fr");
            assertThat(r.resolve("https://example.com/search?q=2")).isNull();
            assertThat(r.resolve("https://example.com/broken")).isNull();
            assertThat(r.resolve("not a url")).isNull();
        }
    }
}
