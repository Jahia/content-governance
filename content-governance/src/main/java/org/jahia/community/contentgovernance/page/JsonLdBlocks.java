package org.jahia.community.contentgovernance.page;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The JSON-LD blocks that a page outputs, as the drawer shows them: the text of each block, its schema.org types,
 * the error of a block that does not parse with its line, and the required properties of its types that it lacks.
 * Example: a Product block with only {@code name} and {@code url} lacks one of {@code offers}, {@code review} or
 * {@code aggregateRating}.
 *
 * <p>Thread safety: stateless.</p>
 */
final class JsonLdBlocks {

    /** The blocks that the values keep: a page with more keeps their count and their errors. */
    static final int MAX_BLOCKS = 10;
    /** The characters of the text of a block that the values keep. */
    static final int MAX_BLOCK_CHARS = 10_000;
    static final String SELECTOR = "script[type=application/ld+json]";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String TYPE = "@type";
    private static final String GRAPH = "@graph";
    private static final String NAME = "name";
    private static final String IMAGE = "image";
    private static final String DESCRIPTION = "description";
    private static final String MAIN_ENTITY = "mainEntity";
    private static final String ADDRESS = "address";

    /**
     * The properties that a search engine needs to show a rich result of a schema.org type, after Google Search
     * Central. Each group lists alternatives: one of them is enough. A type with no required property, such as
     * Article, WebPage or Organization, is not listed.
     */
    private static final Map<String, List<List<String>>> REQUIRED = Map.ofEntries(
            Map.entry("Product", List.of(List.of(NAME), List.of("offers", "review", "aggregateRating"))),
            Map.entry("Event", List.of(List.of(NAME), List.of("startDate"), List.of("location"))),
            Map.entry("Recipe", List.of(List.of(NAME), List.of(IMAGE))),
            Map.entry("JobPosting", List.of(List.of("title"), List.of(DESCRIPTION), List.of("datePosted"),
                    List.of("hiringOrganization"), List.of("jobLocation", "applicantLocationRequirements"))),
            Map.entry("FAQPage", List.of(List.of(MAIN_ENTITY))),
            Map.entry("QAPage", List.of(List.of(MAIN_ENTITY))),
            Map.entry("ProfilePage", List.of(List.of(MAIN_ENTITY))),
            Map.entry("BreadcrumbList", List.of(List.of("itemListElement"))),
            Map.entry("ItemList", List.of(List.of("itemListElement"))),
            Map.entry("LocalBusiness", List.of(List.of(NAME), List.of(ADDRESS))),
            Map.entry("Restaurant", List.of(List.of(NAME), List.of(ADDRESS))),
            Map.entry("Store", List.of(List.of(NAME), List.of(ADDRESS))),
            Map.entry("Hotel", List.of(List.of(NAME), List.of(ADDRESS))),
            Map.entry("Review", List.of(List.of("author"), List.of("itemReviewed"), List.of("reviewRating"))),
            Map.entry("AggregateRating", List.of(List.of("itemReviewed"), List.of("ratingValue"),
                    List.of("ratingCount", "reviewCount"))),
            Map.entry("VideoObject", List.of(List.of(NAME), List.of("thumbnailUrl"), List.of("uploadDate"))),
            Map.entry("Course", List.of(List.of(NAME), List.of(DESCRIPTION))),
            Map.entry("SoftwareApplication", List.of(List.of(NAME), List.of("offers"),
                    List.of("aggregateRating", "review"))),
            Map.entry("Dataset", List.of(List.of(NAME), List.of(DESCRIPTION))),
            Map.entry("Movie", List.of(List.of(NAME), List.of(IMAGE))),
            Map.entry("ImageObject", List.of(List.of("contentUrl"))),
            Map.entry("DiscussionForumPosting", List.of(List.of("author"), List.of("datePublished"),
                    List.of("text", IMAGE, "video"))));

    private JsonLdBlocks() {
    }

    /** Why a block does not parse, and where: the line and the column count from 1 in the text of the block. */
    record ParseError(String message, int line, int column) {
    }

    /**
     * The required properties that one node of a block lacks.
     *
     * @param type    the schema.org type of the node, such as {@code Product}
     * @param anyOf   the properties of which the node has none, such as {@code offers, review, aggregateRating}
     */
    record Missing(String type, List<String> anyOf) {
    }

    /**
     * One JSON-LD block.
     *
     * @param text    the text of the block
     * @param json    the parsed block, or null when it does not parse
     * @param error   why the block does not parse, or null; an empty block has an error with no message
     * @param types   the {@code @type} of each node of the block, in order, without the duplicates
     * @param missing the required properties that its nodes lack
     */
    record Block(String text, JsonNode json, ParseError error, List<String> types, List<Missing> missing) {

        boolean parses() {
            return error == null;
        }
    }

    /**
     * @param html the HTML of a page or of an item
     * @return each JSON-LD block of the HTML, in the order of the document
     */
    static List<Block> read(Document html) {
        List<Block> out = new ArrayList<>();
        for (Element script : html.select(SELECTOR)) {
            out.add(block(script.data()));
        }
        return out;
    }

    static Block block(String text) {
        JsonNode json;
        try {
            json = JSON.readTree(text);
        } catch (JsonProcessingException e) {
            JsonLocation at = e.getLocation();
            return new Block(text, null, new ParseError(e.getOriginalMessage(),
                    at == null ? 1 : Math.max(1, at.getLineNr()), at == null ? 1 : Math.max(1, at.getColumnNr())),
                    List.of(), List.of());
        }
        // readTree gives a missing node for a blank text, where a JSON parser fails.
        if (json == null || json.isMissingNode()) {
            return new Block(text, null, new ParseError(null, 1, 1), List.of(), List.of());
        }
        Set<String> types = new LinkedHashSet<>();
        List<Missing> missing = new ArrayList<>();
        for (JsonNode node : nodes(json)) {
            for (String type : typesOf(node)) {
                types.add(type);
                missing.addAll(missingOf(node, type));
            }
        }
        return new Block(text, json, null, List.copyOf(types), missing);
    }

    /** The groups of required properties of the type of which the node has none. */
    private static List<Missing> missingOf(JsonNode node, String type) {
        return REQUIRED.getOrDefault(localName(type), List.of()).stream()
                .filter(group -> group.stream().noneMatch(property -> has(node, property)))
                .map(group -> new Missing(type, group))
                .toList();
    }

    /**
     * The values that the drawer shows, under {@code jsonLd} of the tags.
     *
     * @param blocks the blocks of the page
     * @return {@code count}, {@code errors} and {@code blocks}: the first {@value #MAX_BLOCKS} blocks, each as
     *     {@code {text, types, error, missing}}, with its text cut at {@value #MAX_BLOCK_CHARS} characters and
     *     {@code cut} true when it was
     */
    static Map<String, Object> values(List<Block> blocks) {
        Map<String, Object> out = summary(blocks);
        List<Map<String, Object>> kept = new ArrayList<>();
        for (Block block : blocks.subList(0, Math.min(MAX_BLOCKS, blocks.size()))) {
            Map<String, Object> value = new LinkedHashMap<>();
            String text = block.text().strip();
            value.put("text", Family.cut(text, MAX_BLOCK_CHARS));
            value.put("cut", text.length() > MAX_BLOCK_CHARS);
            value.put("types", block.types());
            value.put("error", block.error() == null ? null : errorValue(block.error(), block.text()));
            value.put("missing", block.missing().stream()
                    .map(missing -> Map.<String, Object>of("type", missing.type(), "anyOf", missing.anyOf()))
                    .toList());
            kept.add(value);
        }
        out.put("blocks", kept);
        return out;
    }

    /** {@code count} and {@code errors}: the blocks of the page, and those that do not parse. */
    static Map<String, Object> summary(List<Block> blocks) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("count", blocks.size());
        out.put("errors", (int) blocks.stream().filter(block -> !block.parses()).count());
        return out;
    }

    /** The error with its line in the stripped text that the values keep: the leading blank lines are gone. */
    private static Map<String, Object> errorValue(ParseError error, String text) {
        int strippedLines = 0;
        String leading = text.substring(0, text.length() - text.stripLeading().length());
        for (char c : leading.toCharArray()) {
            if (c == '\n') {
                strippedLines++;
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("message", error.message());
        out.put("line", Math.max(1, error.line() - strippedLines));
        out.put("column", error.column());
        return out;
    }

    /** The nodes of a block: the object itself, each item of an array, or each node of its {@code @graph}. */
    private static List<JsonNode> nodes(JsonNode json) {
        List<JsonNode> out = new ArrayList<>();
        if (json.isArray()) {
            json.forEach(item -> out.addAll(nodes(item)));
        } else if (json.isObject()) {
            if (json.path(GRAPH).isArray()) {
                json.path(GRAPH).forEach(item -> out.addAll(nodes(item)));
            }
            if (json.has(TYPE)) {
                out.add(json);
            }
        }
        return out;
    }

    /** The types of a node, as written: {@code "@type": "Product"} or {@code "@type": ["Product", "Car"]}. */
    static List<String> typesOf(JsonNode node) {
        JsonNode type = node.path(TYPE);
        List<String> out = new ArrayList<>();
        if (type.isTextual() && !type.asText().isBlank()) {
            out.add(type.asText().strip());
        } else if (type.isArray()) {
            type.forEach(item -> {
                if (item.isTextual() && !item.asText().isBlank()) {
                    out.add(item.asText().strip());
                }
            });
        }
        return out;
    }

    /** The name of a type without its vocabulary: {@code Product} for {@code https://schema.org/Product}. */
    static String localName(String type) {
        int at = Math.max(type.lastIndexOf('/'), Math.max(type.lastIndexOf(':'), type.lastIndexOf('#')));
        return type.substring(at + 1);
    }

    /** True when the node gives the property a value that is not empty. */
    private static boolean has(JsonNode node, String property) {
        JsonNode value = node.get(property);
        if (value == null || value.isNull()) {
            return false;
        }
        if (value.isTextual()) {
            return !value.asText().isBlank();
        }
        return !value.isContainerNode() || !value.isEmpty();
    }
}
