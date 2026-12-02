package org.jahia.community.contentgovernance.page;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The tags that a page writes more than once, which {@code seo.duplicateTags} reports: an {@code og:*} or
 * {@code twitter:*} property, the meta description, the canonical link, and two JSON-LD blocks of the same
 * {@code @type}. Example: a template writes {@code og:title}, and the mapping of Open Graph &amp; schema.org
 * metadata writes it again.
 *
 * <p>The Open Graph protocol lets a page write several images, videos, sounds and alternate locales: such a
 * property is a duplicate only when one value repeats. A structured property, such as {@code og:image:width},
 * follows its image and is never one.</p>
 *
 * <p>Thread safety: stateless.</p>
 */
final class DuplicateTags {

    private static final Set<String> ARRAYS = Set.of("og:image", "og:video", "og:audio", "og:locale:alternate");
    private static final Set<String> STRUCTURED_OF = Set.of("og:image:", "og:video:", "og:audio:");
    private static final String DESCRIPTION = "description";
    private static final String TAG = "tag";
    private static final String COUNT = "count";

    private DuplicateTags() {
    }

    /**
     * @param html   the HTML of a whole page
     * @param blocks the JSON-LD blocks of the page
     * @return one problem per tag written more than once, in the order of the page, then one per {@code @type}
     *     that several blocks hold
     */
    static List<Family.Hit> problems(Document html, List<JsonLdBlocks.Block> blocks) {
        List<Family.Hit> out = new ArrayList<>();
        valuesByTag(html).forEach((tag, values) -> {
            if (isDuplicate(tag, values)) {
                String name = DESCRIPTION.equals(tag) ? "meta description" : tag;
                out.add(Family.worded("duplicateTag", "The page writes the " + name + " tag " + values.size() + " times",
                        String.join(" | ", values), TAG, name, COUNT, values.size()));
            }
        });
        List<String> canonicals = html.select("link[rel=canonical]").stream().map(link -> link.attr("href").trim())
                .toList();
        if (canonicals.size() > 1) {
            out.add(Family.worded("duplicateTag", "The page writes the canonical link " + canonicals.size() + " times",
                    String.join(" | ", canonicals), TAG, "canonical", COUNT, canonicals.size()));
        }
        blocksByType(blocks).forEach((type, count) -> {
            if (count > 1) {
                out.add(Family.worded("duplicateType", count + " JSON-LD blocks have the type " + type, null,
                        "type", type, COUNT, count));
            }
        });
        return out;
    }

    /** The values of each {@code og:*} and {@code twitter:*} property and of the meta description, in lower case. */
    private static Map<String, List<String>> valuesByTag(Document html) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Element meta : html.select("meta[property], meta[name]")) {
            // A tag names its property with the attribute property, else with name, as Open Graph tags do
            String tag = (meta.hasAttr("property") ? meta.attr("property") : meta.attr("name")).trim()
                    .toLowerCase(Locale.ROOT);
            if (tag.startsWith("og:") || tag.startsWith("twitter:") || DESCRIPTION.equals(tag)) {
                out.computeIfAbsent(tag, ignored -> new ArrayList<>()).add(meta.attr("content").trim());
            }
        }
        return out;
    }

    private static boolean isDuplicate(String tag, List<String> values) {
        if (values.size() < 2 || STRUCTURED_OF.stream().anyMatch(tag::startsWith)) {
            return false;
        }
        return !ARRAYS.contains(tag) || new HashSet<>(values).size() < values.size();
    }

    /** The number of blocks that hold each {@code @type}, a block counting once for each of its types. */
    private static Map<String, Integer> blocksByType(List<JsonLdBlocks.Block> blocks) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (JsonLdBlocks.Block block : blocks) {
            for (String type : new LinkedHashSet<>(block.types())) {
                out.merge(type, 1, Integer::sum);
            }
        }
        return out;
    }
}
