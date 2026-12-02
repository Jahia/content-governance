package org.jahia.community.contentgovernance.geo.check;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The content items of a site scan: the published {@code jmix:mainResource} contents that have an address of their
 * own, such as a news item or an article, scored with the checks of a page. They are kept apart from the pages, so the
 * score of the site and its sections stay the score of its pages.
 *
 * <p>Example: a site with 40 news items and 12 events gives one row per type, with the share of the checks that passed,
 * and keeps the items that failed a check, worst kept first by the order of the scan.</p>
 *
 * <p>Not thread-safe: one accumulator per scan.</p>
 */
public final class ContentItemRollup {

    /** Items with a finding kept in full. Beyond this the tail is not read by anyone. */
    static final int MAX_FAILURES = 500;

    private ContentItemRollup() {
    }

    /** What one scan found on the content items, folded item by item. */
    public static final class Accumulator {
        private final Map<String, int[]> byType = new LinkedHashMap<>();
        private final Map<String, String> labels = new LinkedHashMap<>();
        private final JSONArray failures = new JSONArray();
        private int items;
        private int scored;
        private int passed;
        private int total;
        private int critical;
        private boolean truncated;

        /**
         * @param count       the published content items found under the scope
         * @param isTruncated whether the scan stopped at its limit of items
         */
        public void found(int count, boolean isTruncated) {
            this.items = count;
            this.truncated = isTruncated;
        }

        /**
         * Folds one scored item.
         *
         * @param item   {@code path}, {@code title}, {@code type} (the primary node type) and {@code typeLabel}
         * @param score  {@code passed}, {@code total} and {@code criticalFailed} of the item
         * @param failed the ids of the checks that the item failed
         */
        public void add(JSONObject item, JSONObject score, JSONArray failed) {
            int itemPassed = score.optInt("passed", 0);
            int itemTotal = score.optInt("total", 0);
            scored++;
            passed += itemPassed;
            total += itemTotal;
            if (score.optInt("criticalFailed", 0) > 0) {
                critical++;
            }
            String type = item.optString("type", "");
            labels.putIfAbsent(type, item.optString("typeLabel", type));
            int[] agg = byType.computeIfAbsent(type, k -> new int[3]);
            agg[0]++;
            agg[1] += itemPassed;
            agg[2] += itemTotal;
            if (failed.length() > 0 && failures.length() < MAX_FAILURES) {
                JSONObject row = new JSONObject(item, "path", "title", "type", "typeLabel");
                row.put("passed", itemPassed);
                row.put("total", itemTotal);
                row.put("failed", failed);
                failures.put(row);
            }
        }

        /**
         * @return {@code items}, {@code scored}, {@code percent} (the share of the checks that passed on every item
         *     scored), {@code criticalItems}, {@code truncated}, {@code byType} (one row per type, most items first) and
         *     {@code failures} (the items with a finding)
         */
        public JSONObject toJson() {
            JSONObject out = new JSONObject();
            out.put("items", items);
            out.put("scored", scored);
            out.put("percent", percent(passed, total));
            out.put("criticalItems", critical);
            out.put("truncated", truncated);
            JSONArray types = new JSONArray();
            byType.entrySet().stream()
                    .sorted((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]))
                    .forEach(e -> {
                        JSONObject row = new JSONObject();
                        row.put("type", e.getKey());
                        row.put("label", labels.get(e.getKey()));
                        row.put("items", e.getValue()[0]);
                        row.put("percent", percent(e.getValue()[1], e.getValue()[2]));
                        types.put(row);
                    });
            out.put("byType", types);
            out.put("failures", failures);
            return out;
        }

        private static long percent(int part, int whole) {
            return whole == 0 ? 0 : Math.round(part * 100.0 / whole);
        }
    }
}
