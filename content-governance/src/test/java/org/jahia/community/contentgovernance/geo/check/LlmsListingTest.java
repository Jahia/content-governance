package org.jahia.community.contentgovernance.geo.check;

import org.json.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link LlmsListing}: whether a page is listed in the llms.txt and in the llms-full.txt that cover it, in
 * the formats the llms module writes.
 */
class LlmsListingTest {

    private static final String PAGE = "/home/about.html";
    private static final String LLMS = "# Site\n\n> A site.\n\n## Pages\n\n- [Home](https://www.example.com/home.html): the home\n";
    private static final String FULL = "# Site\n\n---\n\n# Home\n\nSource: https://www.example.com/home.html\n\nWelcome.\n";

    private static LlmsListing.Files site(String llms, String full) {
        return new LlmsListing.Files("/sites/mysite", null, llms, full);
    }

    @Test
    @DisplayName("A page linked from llms.txt and opened by a Source line in llms-full.txt is listed in both")
    void listedInBoth() {
        JSONObject out = LlmsListing.of(List.of(site(
                LLMS + "- [About](https://www.example.com/home/about.html): who we are\n",
                FULL + "\n---\n\n# About\n\nSource: https://www.example.com/home/about.html\n\nWho we are.\n")), PAGE);

        assertThat(out.getJSONObject("llms").getBoolean("served")).isTrue();
        assertThat(out.getJSONObject("llms").getBoolean("listed")).isTrue();
        assertThat(out.getJSONObject("llms").has("section")).isFalse();
        assertThat(out.getJSONObject("llmsFull").getBoolean("listed")).isTrue();
    }

    @Test
    @DisplayName("A page that the files do not name is served but not listed")
    void notListed() {
        JSONObject out = LlmsListing.of(List.of(site(LLMS, FULL)), PAGE);

        assertThat(out.getJSONObject("llms").getBoolean("served")).isTrue();
        assertThat(out.getJSONObject("llms").getBoolean("listed")).isFalse();
        assertThat(out.getJSONObject("llmsFull").getBoolean("served")).isTrue();
        assertThat(out.getJSONObject("llmsFull").getBoolean("listed")).isFalse();
    }

    @Test
    @DisplayName("No file, an empty file or the placeholder of the llms module is not served")
    void notServed() {
        JSONObject out = LlmsListing.of(List.of(site("# Title", "  ")), PAGE);

        assertThat(out.getJSONObject("llms").getBoolean("served")).isFalse();
        assertThat(out.getJSONObject("llmsFull").getBoolean("served")).isFalse();
        assertThat(LlmsListing.of(List.of(), PAGE).getJSONObject("llms").getBoolean("served")).isFalse();
    }

    @Test
    @DisplayName("The file of a section lists the page when the file of the site does not, and names the section")
    void listedBySection() {
        LlmsListing.Files section = new LlmsListing.Files("/sites/mysite/home", "Home",
                "# Home\n\n- [About](/home/about.html)\n", null);
        JSONObject out = LlmsListing.of(List.of(section, site(LLMS, FULL)), PAGE);

        assertThat(out.getJSONObject("llms").getBoolean("listed")).isTrue();
        assertThat(out.getJSONObject("llms").getString("section")).isEqualTo("Home");
        assertThat(out.getJSONObject("llmsFull").getBoolean("served")).isTrue();
        assertThat(out.getJSONObject("llmsFull").getBoolean("listed")).isFalse();
    }

    @ParameterizedTest(name = "{0} is {1}")
    @CsvSource({
            "https://www.example.com/home/about.html, /home/about.html",
            "https://www.example.com/home/about.html.md, /home/about.html",
            "https://www.example.com/home/about.md, /home/about.html",
            "/home/about.html?utm=1#top, /home/about.html",
            "/news/launch, /news/launch"
    })
    @DisplayName("An address is compared on its path, with the Markdown version standing for the page")
    void normalize(String url, String path) {
        assertThat(LlmsListing.normalize(url)).isEqualTo(path);
    }

    @Test
    @DisplayName("A link to the Markdown version of the page lists the page")
    void markdownLink() {
        JSONObject out = LlmsListing.of(List.of(site(LLMS + "- [About](https://www.example.com/home/about.md)\n", null)), PAGE);

        assertThat(out.getJSONObject("llms").getBoolean("listed")).isTrue();
    }
}
