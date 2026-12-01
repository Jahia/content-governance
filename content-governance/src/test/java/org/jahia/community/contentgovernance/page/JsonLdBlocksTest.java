package org.jahia.community.contentgovernance.page;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class JsonLdBlocksTest {

    private static List<JsonLdBlocks.Block> read(String head) {
        return JsonLdBlocks.read(Jsoup.parse("<html><head>" + head + "</head><body></body></html>"));
    }

    private static String script(String json) {
        return "<script type=\"application/ld+json\">" + json + "</script>";
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object value) {
        return (List<Object>) value;
    }

    @Test
    @DisplayName("a Product with only a name and a URL lacks one of offers, review or aggregateRating")
    void aThinProduct_lacksItsOffers() {
        JsonLdBlocks.Block block = read(script("{\"@context\":\"https://schema.org\",\"@type\":\"Product\","
                + "\"name\":\"Luxe - Europe\",\"url\":\"https://luxe.example/agencies/luxe-europe\"}")).get(0);

        assertThat(block.parses()).isTrue();
        assertThat(block.types()).containsExactly("Product");
        assertThat(block.missing()).containsExactly(
                new JsonLdBlocks.Missing("Product", List.of("offers", "review", "aggregateRating")));
    }

    @Test
    @DisplayName("a type with no required property, such as WebPage, lacks nothing")
    void aWebPage_lacksNothing() {
        JsonLdBlocks.Block block = read(script("{\"@type\":\"WebPage\",\"name\":\"Luxe - Europe\"}")).get(0);

        assertThat(block.types()).containsExactly("WebPage");
        assertThat(block.missing()).isEmpty();
    }

    @Test
    @DisplayName("an empty value, an empty list and a null do not count as a value")
    void anEmptyValue_isMissing() {
        JsonLdBlocks.Block block = read(script("{\"@type\":\"Event\",\"name\":\" \",\"startDate\":null,"
                + "\"location\":[]}")).get(0);

        assertThat(block.missing()).extracting(JsonLdBlocks.Missing::anyOf)
                .containsExactly(List.of("name"), List.of("startDate"), List.of("location"));
    }

    @Test
    @DisplayName("the nodes of a @graph and of an array each give their types, and a full URL type is read by its name")
    void aGraph_givesEachNode() {
        JsonLdBlocks.Block block = read(script("{\"@context\":\"https://schema.org\",\"@graph\":["
                + "{\"@type\":\"WebPage\",\"name\":\"Home\"},"
                + "{\"@type\":[\"https://schema.org/Product\",\"Car\"],\"name\":\"Roadster\",\"offers\":{\"price\":1}}]}"))
                .get(0);
        JsonLdBlocks.Block array = read(script("[{\"@type\":\"BreadcrumbList\"},{\"@type\":\"Organization\"}]")).get(0);

        assertThat(block.types()).containsExactly("WebPage", "https://schema.org/Product", "Car");
        assertThat(block.missing()).isEmpty();
        assertThat(array.types()).containsExactly("BreadcrumbList", "Organization");
        assertThat(array.missing()).containsExactly(new JsonLdBlocks.Missing("BreadcrumbList", List.of("itemListElement")));
    }

    @Test
    @DisplayName("a block that does not parse gives its error at its line, counted in the text that the values keep")
    void aBrokenBlock_givesItsLine() {
        List<JsonLdBlocks.Block> blocks = read(script("\n  {\n  \"@type\": \"Product\",\n  \"name\": oops\n}\n")
                + script("   "));

        assertThat(blocks.get(0).parses()).isFalse();
        assertThat(blocks.get(0).error().line()).isEqualTo(4);
        assertThat(blocks.get(0).error().message()).isNotBlank();
        assertThat(blocks.get(1).parses()).as("a blank block").isFalse();
        assertThat(blocks.get(1).error().message()).isNull();

        Map<String, Object> values = JsonLdBlocks.values(blocks);
        assertThat(values).containsEntry("count", 2).containsEntry("errors", 2);
        Map<String, Object> first = map(list(values.get("blocks")).get(0));
        assertThat(first.get("text").toString()).startsWith("{");
        assertThat(map(first.get("error"))).containsEntry("line", 3);
        assertThat(first).containsEntry("types", List.of()).containsEntry("cut", false);
    }

    @Test
    @DisplayName("the values keep the first blocks, and cut a long text")
    void theValues_areBounded() {
        String longName = "x".repeat(JsonLdBlocks.MAX_BLOCK_CHARS);
        StringBuilder head = new StringBuilder(script("{\"@type\":\"Thing\",\"name\":\"" + longName + "\"}"));
        for (int i = 0; i < JsonLdBlocks.MAX_BLOCKS + 2; i++) {
            head.append(script("{\"@type\":\"Thing\"}"));
        }

        Map<String, Object> values = JsonLdBlocks.values(read(head.toString()));

        assertThat(values).containsEntry("count", JsonLdBlocks.MAX_BLOCKS + 3);
        assertThat(list(values.get("blocks"))).hasSize(JsonLdBlocks.MAX_BLOCKS);
        assertThat(map(list(values.get("blocks")).get(0))).containsEntry("cut", true);
    }

    @Test
    @DisplayName("a missing property keeps its type and its alternatives in the values")
    void theMissingProperties_areInTheValues() {
        Map<String, Object> values = JsonLdBlocks.values(read(script("{\"@type\":\"Product\",\"name\":\"A\"}")));

        assertThat(list(map(list(values.get("blocks")).get(0)).get("missing"))).containsExactly(
                Map.of("type", "Product", "anyOf", List.of("offers", "review", "aggregateRating")));
    }
}
