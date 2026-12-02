package org.jahia.community.contentgovernance.geo.check;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

/**
 * The freshness report: buckets by age, groups flagged by their newest item, and the list that opens on what
 * needs attention. The published map is given, so every age here is exact.
 */
class FreshnessTest {

    private static final String SITE = "/sites/acme";
    private static final long DAY = 86_400_000L;

    private final Map<String, PublishedMap.Entry> published = new LinkedHashMap<>();

    private void item(String path, String jcrPath, String type, int days, String language) {
        long at = days < 0 ? -1 : System.currentTimeMillis() - days * DAY;
        published.put(path, new PublishedMap.Entry(jcrPath, jcrPath.substring(jcrPath.lastIndexOf('/') + 1),
                days < 0 ? null : "2026-01-01", at, type, false, "jnt:page".equals(type), language));
    }

    private JSONObject check(String language, int staleDays) throws Exception {
        try (MockedStatic<PublishedMap> map = mockStatic(PublishedMap.class, CALLS_REAL_METHODS)) {
            map.when(() -> PublishedMap.forSite(any(), any())).thenReturn(published);
            return Freshness.check(SITE, language, "https://acme.example", staleDays);
        }
    }

    private static int count(JSONObject out, String label) {
        JSONArray d = out.getJSONArray("distribution");
        for (int i = 0; i < d.length(); i++) {
            if (label.equals(d.getJSONObject(i).getString("label"))) {
                return d.getJSONObject(i).getInt("count");
            }
        }
        throw new AssertionError(label);
    }

    @Test
    void eachAgeFallsInTheBucketItReachesAndTheBoundsAreInclusive() throws Exception {
        int[] days = {0, 30, 31, 90, 91, 180, 181, 365, 366, 2000};
        for (int i = 0; i < days.length; i++) {
            item("/p" + i + ".html", SITE + "/home/p" + i, "jnt:page", days[i], "en");
        }

        JSONObject out = check("en", 0);

        assertThat(count(out, "month")).isEqualTo(2);
        assertThat(count(out, "quarter")).isEqualTo(2);
        assertThat(count(out, "halfYear")).isEqualTo(2);
        assertThat(count(out, "year")).isEqualTo(2);
        assertThat(count(out, "older")).isEqualTo(2);
        assertThat(out.getInt("total")).isEqualTo(10);
        assertThat(out.getInt("staleDays")).as("no threshold: a year").isEqualTo(Freshness.DEFAULT_STALE_DAYS);
        assertThat(out.getString("language")).isEqualTo("en");
    }

    @Test
    void anUndatedItemIsCountedApartAndListedFirstAsTheOldest() throws Exception {
        item("/new.html", SITE + "/home/new", "jnt:page", 2, "en");
        item("/old.html", SITE + "/home/old", "jnt:page", 400, "en");
        item("/nodate.html", SITE + "/home/nodate", "jnt:page", -1, "en");

        JSONObject out = check("en", 365);

        assertThat(out.getInt("total")).isEqualTo(2);
        assertThat(out.getInt("undated")).isEqualTo(1);
        JSONArray items = out.getJSONArray("items");
        assertThat(items.getJSONObject(0).getString("path")).isEqualTo("/nodate.html");
        assertThat(items.getJSONObject(0).isNull("days")).isTrue();
        assertThat(items.getJSONObject(0).isNull("modifiedOn")).isTrue();
        assertThat(items.getJSONObject(0).getBoolean("stale")).as("no date is not a stale date").isFalse();
        assertThat(items.getJSONObject(1).getString("path")).isEqualTo("/old.html");
        assertThat(items.getJSONObject(1).getInt("days")).isEqualTo(400);
        assertThat(items.getJSONObject(1).getBoolean("stale")).isTrue();
        assertThat(items.getJSONObject(1).getString("section")).isEqualTo("home");
        assertThat(items.getJSONObject(1).getString("type")).isEqualTo("jnt:page");
        assertThat(items.getJSONObject(1).getString("jcrPath")).isEqualTo(SITE + "/home/old");
        assertThat(items.getJSONObject(2).getString("path")).isEqualTo("/new.html");
        assertThat(out.getBoolean("itemsTruncated")).isFalse();
    }

    @Test
    void itemsOfTheSameAgeAreListedByPath() throws Exception {
        item("/b.html", SITE + "/home/b", "jnt:page", 10, "en");
        item("/a.html", SITE + "/home/a", "jnt:page", 10, "en");

        JSONArray items = check("en", 365).getJSONArray("items");

        assertThat(items.getJSONObject(0).getString("path")).isEqualTo("/a.html");
    }

    @Test
    void aGroupIsStaleOnlyWhenItsNewestItemIsPastTheThreshold() throws Exception {
        // news: one fresh item keeps the whole section fresh, however old the rest.
        item("/n1.html", SITE + "/news/n1", "jnt:news", 5, "en");
        item("/n2.html", SITE + "/news/n2", "jnt:news", 900, "en");
        // legal: nothing touched since the threshold.
        item("/l1.html", SITE + "/legal/l1", "jnt:page", 120, "en");
        item("/l2.html", SITE + "/legal/l2", "jnt:page", 200, "en");
        item("/l3.html", SITE + "/legal/l3", "jnt:page", 300, "en");

        JSONObject out = check("en", 100);

        JSONArray sections = out.getJSONArray("bySection");
        // Oldest first: the order somebody works through them.
        JSONObject legal = sections.getJSONObject(0);
        assertThat(legal.getString("name")).isEqualTo("legal");
        assertThat(legal.getInt("count")).isEqualTo(3);
        assertThat(legal.getInt("newest")).isEqualTo(120);
        assertThat(legal.getInt("oldest")).isEqualTo(300);
        assertThat(legal.getInt("median")).isEqualTo(200);
        assertThat(legal.getBoolean("stale")).isTrue();
        JSONObject news = sections.getJSONObject(1);
        assertThat(news.getString("name")).isEqualTo("news");
        assertThat(news.getBoolean("stale")).isFalse();
        assertThat(news.getInt("median")).as("the upper middle of an even count").isEqualTo(900);

        JSONArray types = out.getJSONArray("byType");
        assertThat(types.getJSONObject(0).getString("name")).isEqualTo("jnt:page");
        assertThat(types.getJSONObject(0).getBoolean("stale")).isTrue();
        assertThat(types.getJSONObject(1).getBoolean("stale")).isFalse();
        // One stale section and one stale type.
        assertThat(out.getInt("stale")).isEqualTo(2);
    }

    @Test
    void anItemExactlyAtTheThresholdIsNotStale() throws Exception {
        item("/a.html", SITE + "/home/a", "jnt:page", 30, "en");

        JSONObject out = check("en", 30);

        assertThat(out.getJSONArray("items").getJSONObject(0).getBoolean("stale")).isFalse();
        assertThat(out.getJSONArray("bySection").getJSONObject(0).getBoolean("stale")).isFalse();
        assertThat(out.getInt("stale")).isZero();
    }

    @Test
    void onlyTheItemsOfTheLanguageAreAged() throws Exception {
        item("/en.html", SITE + "/home/en", "jnt:page", 10, "en");
        item("/zh.html", SITE + "/home/zh", "jnt:page", 500, "zh_CN");

        JSONObject zh = check("zh_CN", 365);

        assertThat(zh.getInt("total")).isEqualTo(1);
        assertThat(zh.getJSONArray("items").getJSONObject(0).getString("path")).isEqualTo("/zh.html");
        assertThat(zh.getString("language")).isEqualTo("zh_CN");
    }

    @Test
    void anEmptySiteHasEmptyBucketsAndNoGroup() throws Exception {
        JSONObject out = check("en", 365);

        assertThat(out.getInt("total")).isZero();
        assertThat(out.getInt("undated")).isZero();
        assertThat(out.getJSONArray("distribution").length()).isEqualTo(5);
        assertThat(out.getJSONArray("bySection").length()).isZero();
        assertThat(out.getJSONArray("items").length()).isZero();
        assertThat(out.getInt("stale")).isZero();
    }

    @Test
    void anItemWithNoTitleIsListedUnderItsAddress() throws Exception {
        published.put("/untitled.html", new PublishedMap.Entry(SITE + "/home/x", "", "2026-01-01",
                System.currentTimeMillis(), "jnt:page", false, true, "en"));

        JSONObject item = check("en", 365).getJSONArray("items").getJSONObject(0);

        assertThat(item.getString("title")).isEqualTo("/untitled.html");
        assertThat(item.getString("modifiedOn")).isEqualTo("2026-01-01");
    }

    @Test
    void theListIsCutAtFiveThousandRowsAndSaysSo() throws Exception {
        for (int i = 0; i < 5001; i++) {
            item("/p" + i + ".html", SITE + "/home/p" + i, "jnt:page", i % 400, "en");
        }

        JSONObject out = check("en", 365);

        assertThat(out.getJSONArray("items").length()).isEqualTo(5000);
        assertThat(out.getBoolean("itemsTruncated")).isTrue();
        assertThat(out.getInt("total")).isEqualTo(5001);
    }
}
