package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.geo.LocalSite;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

/** The comparison of a sitemap with the published pages, every finding at once, and the fetch that feeds it. */
class SitemapCompareTest {

    private static PublishedMap.Entry page(String jcrPath, String modifiedOn, boolean noindex) {
        return new PublishedMap.Entry(jcrPath, jcrPath, modifiedOn, -1, "jnt:page", noindex, true, "en");
    }

    @Test
    void reportsEachFindingOnceAndPairsRedirects() {
        Map<String, PublishedMap.Entry> published = new LinkedHashMap<>();
        published.put("/home.html", page("/sites/s/home", "2026-10-01", false));
        published.put("/about.html", page("/sites/s/home/about", "2026-10-01", true));
        published.put("/nice", page("/sites/s/home/offer", "2026-10-01", false));
        published.put("/news.html", page("/sites/s/home/news", "2026-10-01", false));

        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("/home.html", "2026-09-01");
        entries.put("/about.html", "2026-10-01");
        entries.put("/home/offer.html", null);
        entries.put("/ghost.html", null);

        JSONObject out = new JSONObject();
        SitemapCheck.compare(out, "/sites/s", entries, published);

        // The vanity page is listed under the address that redirects to it: one redirect finding,
        // neither "missing" for /nice nor "unknown" for /home/offer.html.
        assertThat(out.getJSONArray("redirects").length()).isEqualTo(1);
        assertThat(out.getJSONArray("redirects").getJSONObject(0).getString("path")).isEqualTo("/nice");
        assertThat(out.getJSONArray("redirects").getJSONObject(0).getString("detail")).isEqualTo("/home/offer.html");
        assertThat(out.getJSONArray("missing").length()).isEqualTo(1);
        assertThat(out.getJSONArray("missing").getJSONObject(0).getString("path")).isEqualTo("/news.html");
        assertThat(out.getJSONArray("unknown").length()).isEqualTo(1);
        assertThat(out.getJSONArray("unknown").getJSONObject(0).getString("path")).isEqualTo("/ghost.html");
        assertThat(out.getJSONArray("noindexListed").length()).isEqualTo(1);
        assertThat(out.getJSONArray("noindexListed").getJSONObject(0).getString("path")).isEqualTo("/about.html");
        assertThat(out.getJSONArray("staleDate").length()).isEqualTo(1);
        assertThat(out.getJSONArray("staleDate").getJSONObject(0).getString("detail")).isEqualTo("2026-09-01 → 2026-10-01");
        assertThat(out.getBoolean("agrees")).isFalse();
    }

    @Test
    void agreesWhenEveryPublishedPageIsListedWithItsDate() {
        Map<String, PublishedMap.Entry> published = new LinkedHashMap<>();
        published.put("/home.html", page("/sites/s/home", "2026-10-01", false));
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("/home.html", "2026-10-01T08:00:00Z");

        JSONObject out = new JSONObject();
        SitemapCheck.compare(out, "/sites/s", entries, published);

        assertThat(out.getBoolean("agrees")).isTrue();
    }

    /**
     * The whole check against a site served locally: the sitemap is fetched content, so an index, an HTML page
     * answered in its place and a missing file each give their own answer.
     */
    @Nested
    class Fetched {

        private final Map<String, PublishedMap.Entry> published = new LinkedHashMap<>();

        private JSONObject check(LocalSite site) throws Exception {
            try (MockedStatic<PublishedMap> map = mockStatic(PublishedMap.class, CALLS_REAL_METHODS)) {
                map.when(() -> PublishedMap.forSite(any(), any())).thenReturn(published);
                return SitemapCheck.check("/sites/s", "en", site.base() + "/", 3000, 100_000);
            }
        }

        @Test
        void anIndexIsFollowedOneLevelDownAndItsEntriesComparedWithThePublishedPages() throws Exception {
            published.put("/home.html", page("/sites/s/home", "2026-10-01", false));
            published.put("/news.html", page("/sites/s/home/news", "2026-10-01", false));
            try (LocalSite site = new LocalSite()) {
                site.serve("/sitemap.xml", "<?xml version=\"1.0\"?><sitemapindex>"
                        + "<sitemap><loc>" + site.base() + "/sitemap-en.xml</loc></sitemap>"
                        + "<sitemap><loc>" + site.base() + "/nested-index.xml</loc></sitemap>"
                        + "<sitemap><loc>https://elsewhere.example/sitemap.xml</loc></sitemap>"
                        + "<sitemap><lastmod>2026-01-01</lastmod></sitemap></sitemapindex>")
                        .serve("/sitemap-en.xml", "<urlset><url><loc> " + site.base() + "/home.html </loc>"
                                + "<lastmod>2026-10-01</lastmod></url><url><loc>" + site.base() + "/ghost.html</loc></url>"
                                + "<url><lastmod>2026-10-01</lastmod></url></urlset>")
                        .serve("/nested-index.xml", "<sitemapindex><sitemap><loc>" + site.base()
                                + "/deeper.xml</loc></sitemap></sitemapindex>")
                        .serve("/deeper.xml", "<urlset><url><loc>" + site.base() + "/deep.html</loc></url></urlset>");

                JSONObject out = check(site);

                assertThat(out.getBoolean("present")).isTrue();
                assertThat(out.getInt("status")).isEqualTo(200);
                assertThat(out.getString("url")).isEqualTo(site.base() + "/sitemap.xml");
                assertThat(out.getString("sitePath")).isEqualTo("/sites/s");
                assertThat(out.getString("language")).isEqualTo("en");
                // An index inside an index is not followed, and a child on another host is never fetched.
                assertThat(out.getInt("entries")).isEqualTo(2);
                assertThat(site.requested()).containsExactly("/sitemap.xml", "/sitemap-en.xml", "/nested-index.xml");
                assertThat(out.getInt("published")).isEqualTo(2);
                assertThat(out.getJSONArray("missing").getJSONObject(0).getString("path")).isEqualTo("/news.html");
                assertThat(out.getJSONArray("unknown").getJSONObject(0).getString("path")).isEqualTo("/ghost.html");
                assertThat(out.getBoolean("agrees")).isFalse();
            }
        }

        @Test
        void anHtmlPageAnsweredForTheSitemapIsNotOne() throws Exception {
            try (LocalSite site = new LocalSite()) {
                site.serve("/sitemap.xml", 200, "text/html", "<html><body>Welcome</body></html>");

                JSONObject out = check(site);

                assertThat(out.getBoolean("present")).isFalse();
                assertThat(out.getString("reason")).isEqualTo("notSitemap");
                assertThat(out.has("missing")).as("nothing compared, so nothing reported missing").isFalse();
            }
        }

        @Test
        void aMissingSitemapIsNoneWithItsStatus() throws Exception {
            try (LocalSite site = new LocalSite()) {
                JSONObject out = check(site);

                assertThat(out.getBoolean("present")).isFalse();
                assertThat(out.getString("reason")).isEqualTo("none");
                assertThat(out.getInt("status")).isEqualTo(404);
                assertThat(out.has("error")).isFalse();
            }
        }
    }

    /** What the drawer asks of a stored comparison for the page in front of it. */
    @Nested
    class ForOnePage {

        private final JSONObject report = new JSONObject().put("present", true)
                .put("missing", new JSONArray()
                        .put(new JSONObject().put("jcrPath", "/sites/s/home").put("language", "fr"))
                        .put(new JSONObject().put("jcrPath", "/sites/s/home/legacy")))
                .put("staleDate", new JSONArray()
                        .put(new JSONObject().put("jcrPath", "/sites/s/home").put("language", "zh_CN")
                                .put("detail", "2026-01-01 → 2026-10-01")))
                .put("noindexListed", new JSONArray()
                        .put(new JSONObject().put("jcrPath", "/sites/s/home/about").put("language", "")));

        @Test
        void aRowCountsForItsLanguageOrForEveryLanguageWhenItNamesNone() {
            assertThat(SitemapCheck.isMissing(report, "/sites/s/home", "fr")).isTrue();
            assertThat(SitemapCheck.isMissing(report, "/sites/s/home", "en")).isFalse();
            assertThat(SitemapCheck.isMissing(report, "/sites/s/home/legacy", "en")).isTrue();
            assertThat(SitemapCheck.staleDetail(report, "/sites/s/home", "zh_CN")).isEqualTo("2026-01-01 → 2026-10-01");
            assertThat(SitemapCheck.staleDetail(report, "/sites/s/home", "fr")).isNull();
            assertThat(SitemapCheck.isNoindexListed(report, "/sites/s/home/about", "de")).isTrue();
        }

        @Test
        void aReportWithNoSitemapOrNoPageSaysNothing() {
            assertThat(SitemapCheck.isMissing(new JSONObject(report.toString()).put("present", false),
                    "/sites/s/home", "fr")).isFalse();
            assertThat(SitemapCheck.isMissing(null, "/sites/s/home", "fr")).isFalse();
            assertThat(SitemapCheck.isMissing(report, null, "fr")).isFalse();
            assertThat(SitemapCheck.isNoindexListed(new JSONObject().put("present", true), "/x", "en")).isFalse();
        }
    }
}
