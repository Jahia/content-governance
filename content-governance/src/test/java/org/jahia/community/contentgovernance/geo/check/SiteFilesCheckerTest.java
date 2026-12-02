package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.geo.LocalSite;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The three files at the root of a site, fetched over HTTP from a site served locally: robots.txt read for every
 * AI crawler, llms.txt checked for its structure, llms-full.txt for its presence. They are fetched content, so
 * what a server answers instead of them matters as much as the files.
 */
class SiteFilesCheckerTest {

    private static final String ROBOTS = "User-agent: GPTBot\nDisallow: /private\n\nUser-agent: *\nAllow: /\n\n"
            + "Sitemap: https://acme.example/sitemap.xml\n";
    private static final String LLMS = "# Acme\n\n> What Acme sells.\n\n## Products\n\n- [Kettle](https://acme.example/k)\n"
            + "- [Toaster](https://acme.example/t)\n\n## About\n\n- [Us](https://acme.example/us)\n";

    private static JSONObject agent(JSONObject robots, String name) {
        JSONArray agents = robots.getJSONArray("agents");
        for (int i = 0; i < agents.length(); i++) {
            if (name.equals(agents.getJSONObject(i).getString("name"))) {
                return agents.getJSONObject(i);
            }
        }
        throw new AssertionError(name);
    }

    @Test
    void theRobotsFileIsReadForEveryAiCrawlerOnThePage() throws Exception {
        try (LocalSite site = new LocalSite()) {
            site.serve("/robots.txt", ROBOTS).serve("/llms.txt", LLMS).serve("/llms-full.txt", "# Acme, in full\n");

            JSONObject out = SiteFilesChecker.check(site.base(), "/private/offer.html", 3000, 100_000);

            assertThat(out.getString("baseUrl")).isEqualTo(site.base());
            JSONObject robots = out.getJSONObject("robots");
            assertThat(robots.getInt("status")).isEqualTo(200);
            assertThat(robots.getBoolean("present")).isTrue();
            assertThat(robots.getInt("bytes")).isEqualTo(ROBOTS.length());
            assertThat(robots.getJSONArray("sitemaps").toList()).containsExactly("https://acme.example/sitemap.xml");
            assertThat(robots.getJSONArray("declaredAgents").toList()).containsExactly("GPTBot", "*");
            assertThat(robots.getString("rawBody")).isEqualTo(ROBOTS);
            assertThat(robots.getString("pagePath")).isEqualTo("/private/offer.html");
            JSONObject gpt = agent(robots, "GPTBot");
            assertThat(gpt.getBoolean("allowed")).isFalse();
            assertThat(gpt.getBoolean("namedExplicitly")).isTrue();
            assertThat(gpt.getString("rule")).isEqualTo("Disallow: /private");
            assertThat(robots.getInt("namedAiBotCount")).isEqualTo(1);
            assertThat(robots.getInt("disallowedAiBotCount")).isEqualTo(1);
            assertThat(robots.getJSONArray("agents").length()).isEqualTo(SiteFilesChecker.AI_TOKENS.size());
            assertThat(SiteFilesChecker.rulesFrom(robots, robots.getString("rawBody"))
                    .evaluate("GPTBot", "/private/x").allowed).isFalse();

            JSONObject llms = out.getJSONObject("llms");
            assertThat(llms.getBoolean("present")).isTrue();
            assertThat(llms.getString("h1")).isEqualTo("Acme");
            assertThat(llms.getBoolean("hasSummary")).isTrue();
            assertThat(llms.getInt("sections")).isEqualTo(2);
            assertThat(llms.getInt("links")).isEqualTo(3);
            assertThat(llms.getString("rawBody")).isEqualTo(LLMS);
            assertThat(llms.getString("contentType")).startsWith("text/plain");
            // The full file is only checked for presence, never for its structure.
            JSONObject full = out.getJSONObject("llmsFull");
            assertThat(full.getBoolean("present")).isTrue();
            assertThat(full.has("h1")).isFalse();
            assertThat(site.requested()).containsExactly("/robots.txt", "/llms.txt", "/llms-full.txt");
        }
    }

    @Test
    void aSiteWithoutTheFilesAllowsEverythingAndHasNoLlmsFile() throws Exception {
        try (LocalSite site = new LocalSite()) {
            JSONObject out = SiteFilesChecker.check(site.base(), "/", 3000, 100_000);

            JSONObject robots = out.getJSONObject("robots");
            assertThat(robots.getInt("status")).isEqualTo(404);
            assertThat(robots.getBoolean("present")).isFalse();
            assertThat(robots.getBoolean("everythingAllowed")).isTrue();
            assertThat(robots.has("agents")).isFalse();
            assertThat(SiteFilesChecker.rulesFrom(robots, "User-agent: *\nDisallow: /").evaluate("GPTBot", "/").allowed)
                    .as("an absent robots.txt says nothing, whatever body came with the 404").isTrue();
            JSONObject llms = out.getJSONObject("llms");
            assertThat(llms.getBoolean("present")).isFalse();
            assertThat(llms.getInt("status")).isEqualTo(404);
            assertThat(llms.getInt("bytes")).as("the body of the error page is read").isEqualTo("not found".length());
            assertThat(llms.has("rawBody")).isFalse();
        }
    }

    @Test
    void anHtmlPageServedForLlmsTxtIsNotAnLlmsFile() throws Exception {
        try (LocalSite site = new LocalSite()) {
            site.serve("/llms.txt", 200, "text/plain", "  <!DOCTYPE html><html><body>Home</body></html>")
                    .serve("/llms-full.txt", 200, "text/html; charset=UTF-8", "# Looks like markdown");

            JSONObject out = SiteFilesChecker.check(site.base(), "/", 3000, 100_000);

            assertThat(out.getJSONObject("llms").getBoolean("present")).isFalse();
            assertThat(out.getJSONObject("llms").getBoolean("servedHtmlInstead")).isTrue();
            assertThat(out.getJSONObject("llmsFull").getBoolean("present")).as("served as text/html").isFalse();
            assertThat(out.getJSONObject("llmsFull").getBoolean("servedHtmlInstead")).isTrue();
        }
    }

    @Test
    void anEmptyOrUnstructuredLlmsFileSaysWhatItLacks() throws Exception {
        try (LocalSite site = new LocalSite()) {
            site.serve("/llms.txt", "Just some text, no heading.\n").serve("/llms-full.txt", "   \n");

            JSONObject out = SiteFilesChecker.check(site.base(), "/", 3000, 100_000);

            JSONObject llms = out.getJSONObject("llms");
            assertThat(llms.getBoolean("present")).isTrue();
            assertThat(llms.isNull("h1")).isTrue();
            assertThat(llms.getBoolean("hasSummary")).isFalse();
            assertThat(llms.getInt("sections")).isZero();
            assertThat(llms.getInt("links")).isZero();
            assertThat(out.getJSONObject("llmsFull").getBoolean("present")).as("blank is absent").isFalse();
        }
    }

    @Test
    void aBodyLargerThanTheLimitIsCutAtTheChunkThatReachesIt() throws Exception {
        try (LocalSite site = new LocalSite()) {
            site.serve("/big.txt", "x".repeat(50_000));

            SiteFilesChecker.Fetched f = SiteFilesChecker.fetch(site.base() + "/big.txt", site.base(), 3000, 10_000);

            assertThat(f.status).isEqualTo(200);
            assertThat(f.body.length()).isBetween(10_000, 10_000 + 8192);
            assertThat(f.error).isNull();
        }
    }

    @Test
    void aUrlOutsideTheSiteIsNeverFetched() throws Exception {
        try (LocalSite site = new LocalSite()) {
            SiteFilesChecker.Fetched f = SiteFilesChecker.fetch("http://127.0.0.2:1/robots.txt", site.base(), 3000, 1000);

            assertThat(f.status).isNull();
            assertThat(f.error).isEqualTo("IOException");
            assertThat(site.requested()).isEmpty();
        }
    }
}
