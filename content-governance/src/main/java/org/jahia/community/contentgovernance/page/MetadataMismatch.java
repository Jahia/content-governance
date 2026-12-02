package org.jahia.community.contentgovernance.page;

import com.fasterxml.jackson.databind.JsonNode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The sources of metadata of a page that disagree, which {@code seo.metadataMismatch} reports:
 * <ul>
 *     <li>{@code og:type} and the {@code @type} of the JSON-LD blocks, such as {@code website} and a Product;</li>
 *     <li>{@code og:title} and the {@code headline} or the {@code name} of a JSON-LD block;</li>
 *     <li>{@code og:url}, the canonical URL and the {@code url} of a JSON-LD block.</li>
 * </ul>
 *
 * <p>A JSON-LD block describes several things: a type of the table below says what the page is, and another type,
 * such as Organization or BreadcrumbList, is left out. A title agrees with a name that it holds, as a template
 * adds the name of the site to it. The page check renders the page in the edit workspace, where Jahia and a
 * template write the preview URL of the page itself: such a URL is left out of the comparison.</p>
 *
 * <p>Thread safety: stateless.</p>
 */
final class MetadataMismatch {

    private static final String WEBSITE = "website";
    private static final String ARTICLE = "article";
    /** The kind of page of each schema.org type that says what a page is. */
    private static final Map<String, String> KIND_OF_TYPE = kinds();
    /** The servlet path of the live render, which a language follows: {@code /cms/render/live/en/sites/luxe/home}. */
    private static final String LIVE_RENDER = "/cms/render/live/";
    private static final String PRODUCT = "product";
    private static final String PLACE = "place";
    private static final String PROPERTY = "property";
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final String OG_URL = OpenGraphTags.OG_URL;
    private static final String CANONICAL = "canonical";
    private static final String JSON_LD_URL = "JSON-LD url";

    private MetadataMismatch() {
    }

    private static Map<String, String> kinds() {
        Map<String, String> out = new LinkedHashMap<>();
        for (String type : List.of("WebPage", "CollectionPage", "AboutPage", "ContactPage", "FAQPage", "QAPage",
                "SearchResultsPage", "ItemPage", "CheckoutPage", "MedicalWebPage")) {
            out.put(type, WEBSITE);
        }
        for (String type : List.of("Article", "NewsArticle", "BlogPosting", "Report", "ScholarlyArticle", "TechArticle",
                "SocialMediaPosting", "LiveBlogPosting", "OpinionNewsArticle", "AnalysisNewsArticle")) {
            out.put(type, ARTICLE);
        }
        for (String type : List.of("Product", "ProductGroup", "ProductModel", "IndividualProduct", "Car", "Vehicle")) {
            out.put(type, PRODUCT);
        }
        for (String type : List.of("Person", "ProfilePage")) {
            out.put(type, "profile");
        }
        out.put("Book", "book");
        for (String type : List.of("VideoObject", "Movie", "TVSeries", "TVEpisode", "Clip")) {
            out.put(type, "video");
        }
        for (String type : List.of("MusicRecording", "MusicAlbum", "MusicPlaylist", "MusicGroup")) {
            out.put(type, "music");
        }
        for (String type : List.of("Place", "LocalBusiness", "Restaurant", "Store", "Hotel", "TouristAttraction")) {
            out.put(type, PLACE);
        }
        return Map.copyOf(out);
    }

    /** The kind of page of an {@code og:type}: {@code video.movie} is a video, {@code business.business} a place. */
    static String kindOfOgType(String ogType) {
        String type = ogType.trim().toLowerCase(Locale.ROOT);
        if (type.startsWith("video.")) {
            return "video";
        }
        if (type.startsWith("music.")) {
            return "music";
        }
        if (type.startsWith(PRODUCT) || "og:product".equals(type)) {
            return PRODUCT;
        }
        if (type.equals(PLACE) || type.startsWith("business.") || type.startsWith("restaurant.")) {
            return PLACE;
        }
        return Set.of(WEBSITE, ARTICLE, "profile", "book").contains(type) ? type : null;
    }

    /** A node of a JSON-LD block that says what the page is, with its first such type and its kind. */
    private record Subject(JsonNode node, String type, String kind) {
    }

    /**
     * @param html   the HTML of a whole page
     * @param blocks the JSON-LD blocks of the page
     * @param path   the path of the page that the HTML renders
     * @return the problems: the type, then the titles, then each pair of URLs that disagree
     */
    static List<Family.Hit> problems(Document html, List<JsonLdBlocks.Block> blocks, String path) {
        List<Subject> subjects = subjects(blocks);
        List<Family.Hit> out = new ArrayList<>();
        String ogType = SeoChecks.meta(html, PROPERTY, "og:type");
        typeMismatch(ogType, subjects, out);
        String ogTitle = SeoChecks.meta(html, PROPERTY, "og:title");
        if (!ogTitle.isEmpty()) {
            for (Subject subject : subjects) {
                String key = subject.node().hasNonNull("headline") ? "headline" : "name";
                String name = subject.node().path(key).asText("").trim();
                if (!name.isEmpty() && !agree(ogTitle, name)) {
                    out.add(Family.worded("titleMismatch", "The og:title tag and the " + key + " of the JSON-LD "
                            + subject.type() + " differ", ogTitle + " ≠ " + name, "type", subject.type(), PROPERTY, key));
                }
            }
        }
        urlMismatch(html, subjects, path, out);
        return out;
    }

    private static void typeMismatch(String ogType, List<Subject> subjects, List<Family.Hit> out) {
        String kind = ogType.isEmpty() ? null : kindOfOgType(ogType);
        if (kind == null || subjects.isEmpty()) {
            return;
        }
        boolean matches = subjects.stream().anyMatch(subject -> subject.kind().equals(kind));
        // A page of the kind website may hold a WebPage and nothing more precise; a Product says what it is
        Subject other = subjects.stream().filter(subject -> !subject.kind().equals(kind) && !subject.kind().equals(WEBSITE))
                .findFirst().orElse(null);
        if (WEBSITE.equals(kind) ? other != null : !matches) {
            String type = other != null ? other.type() : subjects.get(0).type();
            out.add(Family.worded("typeMismatch", "The og:type tag is " + ogType + ", and the JSON-LD block is a "
                    + type, null, "ogType", ogType, "type", type));
        }
    }

    private static void urlMismatch(Document html, List<Subject> subjects, String path, List<Family.Hit> out) {
        Map<String, String> urls = new LinkedHashMap<>();
        urls.put(OG_URL, SeoChecks.meta(html, PROPERTY, OG_URL));
        Element canonical = html.selectFirst("link[rel=canonical]");
        urls.put(CANONICAL, canonical == null ? "" : canonical.attr("href").trim());
        urls.put(JSON_LD_URL, subjects.stream().map(subject -> subject.node().path("url").asText("").trim())
                .filter(url -> !url.isEmpty()).findFirst().orElse(""));
        // The edit workspace writes the preview URL of the page itself, where the live page writes its live URL
        urls.values().removeIf(url -> url.isEmpty() || OpenGraphTags.isPreviewOf(url, path));
        List<String> sources = new ArrayList<>(urls.keySet());
        for (int i = 0; i < sources.size(); i++) {
            for (int j = i + 1; j < sources.size(); j++) {
                String first = sources.get(i);
                String second = sources.get(j);
                if (!samePage(urls.get(first), urls.get(second))) {
                    out.add(Family.worded("urlMismatch", "The " + first + " and the " + second
                                    + " point to different pages", urls.get(first) + " ≠ " + urls.get(second),
                            "first", first, "second", second));
                }
            }
        }
    }

    /** The nodes of the blocks whose type says what the page is, in the order of the page. */
    private static List<Subject> subjects(List<JsonLdBlocks.Block> blocks) {
        List<Subject> out = new ArrayList<>();
        for (JsonLdBlocks.Block block : blocks) {
            if (!block.parses()) {
                continue;
            }
            for (JsonNode node : JsonLdBlocks.nodes(block.json())) {
                JsonLdBlocks.typesOf(node).stream()
                        .filter(type -> KIND_OF_TYPE.containsKey(JsonLdBlocks.localName(type)))
                        .findFirst()
                        .ifPresent(type -> out.add(new Subject(node, type, KIND_OF_TYPE.get(JsonLdBlocks.localName(type)))));
            }
        }
        return out;
    }

    /** True when one title holds the other, whatever the case and the spaces: "Luxe - Europe | Luxe" holds "Luxe - Europe". */
    static boolean agree(String title, String name) {
        String a = normal(title);
        String b = normal(name);
        return a.contains(b) || b.contains(a);
    }

    private static String normal(String text) {
        return SPACES.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    /**
     * True when two URLs name the same page, whatever their scheme and host, which the render of the server may
     * give as {@code localhost}: a live URL of Jahia counts as its path under the site, and a trailing slash or
     * {@code .html} does not count.
     */
    static boolean samePage(String first, String second) {
        return pageOf(first).equals(pageOf(second));
    }

    private static String pageOf(String url) {
        String path = OpenGraphTags.pathOf(url);
        int live = path.indexOf(LIVE_RENDER);
        if (live >= 0) {
            // The path after the language that follows the servlet path
            int language = path.indexOf('/', live + LIVE_RENDER.length());
            path = language < 0 ? "/" : path.substring(language);
        }
        if (path.endsWith(".html")) {
            path = path.substring(0, path.length() - ".html".length());
        }
        while (path.endsWith("/") && path.length() > 1) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }
}
