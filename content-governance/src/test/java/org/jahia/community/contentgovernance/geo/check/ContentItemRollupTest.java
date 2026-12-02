package org.jahia.community.contentgovernance.geo.check;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ContentItemRollupTest {

    private static JSONObject item(String path, String type, String label) {
        return new JSONObject().put("path", path).put("title", path).put("type", type).put("typeLabel", label);
    }

    private static JSONObject score(int passed, int total, int critical) {
        return new JSONObject().put("passed", passed).put("total", total).put("criticalFailed", critical);
    }

    @Test
    void scoresTheItemsByTypeAndKeepsThoseWithAFinding() {
        ContentItemRollup.Accumulator rollup = new ContentItemRollup.Accumulator();
        rollup.found(3, false);
        rollup.add(item("/sites/a/news/one", "jnt:news", "News"), score(10, 10, 0), new JSONArray());
        rollup.add(item("/sites/a/news/two", "jnt:news", "News"), score(6, 10, 1), new JSONArray().put("dateModified"));
        rollup.add(item("/sites/a/events/one", "jnt:event", "Event"), score(9, 10, 0), new JSONArray().put("canonical"));

        JSONObject out = rollup.toJson();

        assertThat(out.getInt("items")).isEqualTo(3);
        assertThat(out.getInt("scored")).isEqualTo(3);
        assertThat(out.getLong("percent")).isEqualTo(83);
        assertThat(out.getInt("criticalItems")).isEqualTo(1);
        assertThat(out.getBoolean("truncated")).isFalse();
        JSONObject news = out.getJSONArray("byType").getJSONObject(0);
        assertThat(news.getString("type")).isEqualTo("jnt:news");
        assertThat(news.getString("label")).isEqualTo("News");
        assertThat(news.getInt("items")).isEqualTo(2);
        assertThat(news.getLong("percent")).isEqualTo(80);
        JSONArray failures = out.getJSONArray("failures");
        assertThat(failures.length()).isEqualTo(2);
        assertThat(failures.getJSONObject(0).getString("path")).isEqualTo("/sites/a/news/two");
        assertThat(failures.getJSONObject(0).getJSONArray("failed").getString(0)).isEqualTo("dateModified");
    }

    @Test
    void givesNothingForASiteWithNoItem() {
        ContentItemRollup.Accumulator rollup = new ContentItemRollup.Accumulator();
        rollup.found(0, false);

        JSONObject out = rollup.toJson();

        assertThat(out.getInt("items")).isZero();
        assertThat(out.getLong("percent")).isZero();
        assertThat(out.getJSONArray("byType").length()).isZero();
        assertThat(out.getJSONArray("failures").length()).isZero();
    }
}
