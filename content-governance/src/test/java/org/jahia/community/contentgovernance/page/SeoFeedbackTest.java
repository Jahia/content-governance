package org.jahia.community.contentgovernance.page;

import org.jahia.community.contentgovernance.check.CheckRegistry;
import org.jahia.community.contentgovernance.check.Registries;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.html.rules.Scope;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The Open Graph and schema.org feedback, on pages like the luxe home and the agencies of luxe and simple-luxe. */
class SeoFeedbackTest {

    private static final String HOME = "/sites/luxe/home";
    private static final String AGENCY = "/sites/simple-luxe/contents/agencies/luxe-europe";

    private static String ld(String json) {
        return "<script type='application/ld+json'>" + json + "</script>";
    }

    private static String og(String property, String content) {
        return "<meta property='" + property + "' content='" + content + "'>";
    }

    private static Document page(String head) {
        return Jsoup.parse("<html><head>" + head + "</head><body></body></html>");
    }

    private static List<JsonLdBlocks.Block> blocks(Document html) {
        return JsonLdBlocks.read(html);
    }

    private static List<String> texts(List<Family.Hit> hits) {
        return hits.stream().map(Family.Hit::text).toList();
    }

    /** The findings of the SEO checks on a whole page, with the shipped rules. */
    private static List<Finding> run(String path, String head) {
        CheckRegistry registry = new CheckRegistry();
        Family.checks(SeoChecks.IDS, "test:seo", SeoChecks::read).forEach((id, check) -> Registries.bind(registry, check, id));
        return Registries.run(registry, ContentRules.base(), HtmlCheck.input(path, "en", page(head), Scope.PAGE));
    }

    @Nested
    class OpenGraph {

        @Test
        @DisplayName("the luxe home: a size in px, and a preview og:url of another page, each give a worded finding")
        void theLuxeHome_givesItsDefects() {
            Document html = page(og("og:title", "Luxe") + og("og:description", "Luxury estates") + og("og:type", "website")
                    + og("og:image", "http://localhost/files/live/sites/luxe/files/home.jpg")
                    + og("og:image:width", "1728px") + og("og:image:height", "972")
                    + og("og:url", "http://localhost/cms/render/default/en/sites/luxe/home/estates.html"));

            List<Family.Hit> hits = OpenGraphTags.problems(html, HOME);

            assertThat(texts(hits)).containsExactly("The og:url tag points to a preview URL",
                    "The og:image:width tag is not a whole number");
            assertThat(hits.get(1).values()).containsEntry("problem", "notWholeNumber")
                    .containsEntry("tag", "og:image:width").containsEntry("value", "1728px");
            assertThat(hits.get(1).context()).isEqualTo("1728px");
        }

        @Test
        @DisplayName("the preview URL of the page itself is no problem: the live page writes its live URL there")
        void thePreviewOfThePage_isNoProblem() {
            Document html = page(og("og:url", "http://localhost/cms/render/default/en/sites/luxe/home.html"));

            assertThat(texts(OpenGraphTags.problems(html, HOME))).doesNotContain("The og:url tag points to a preview URL");
            assertThat(texts(OpenGraphTags.problems(page(og("og:url", "/home")), HOME)))
                    .contains("The og:url tag is not an absolute URL");
        }

        @Test
        @DisplayName("each missing tag is one finding that names it")
        void eachMissingTag_isAFinding() {
            List<Family.Hit> hits = OpenGraphTags.problems(page(og("og:title", "Luxe - Europe") + og("og:type", "article")
                    + og("og:url", "https://luxe.example/agencies/luxe-europe") + og("og:description", "Agency")), AGENCY);

            assertThat(texts(hits)).containsExactly("The page has no og:image tag");
            assertThat(hits.get(0).values()).containsEntry("problem", "missingTag").containsEntry("tag", "og:image");
        }
    }

    @Nested
    class Duplicates {

        @Test
        @DisplayName("a tag written twice, a second meta description, a second canonical link and two blocks of one type")
        void eachDuplicate_isAFinding() {
            Document html = page(og("og:title", "Luxe") + og("og:title", "Luxe - Home")
                    + "<meta name='description' content='One'><meta name='DESCRIPTION' content='Two'>"
                    + "<link rel='canonical' href='/a'><link rel='canonical' href='/b'>"
                    + "<meta name='twitter:card' content='summary'><meta name='twitter:card' content='summary'>"
                    + ld("{\"@type\":\"Organization\",\"name\":\"Luxe\"}") + ld("{\"@graph\":[{\"@type\":\"Organization\"}]}"));

            List<Family.Hit> hits = DuplicateTags.problems(html, blocks(html));

            assertThat(texts(hits)).containsExactly("The page writes the og:title tag 2 times",
                    "The page writes the meta description tag 2 times", "The page writes the twitter:card tag 2 times",
                    "The page writes the canonical link 2 times", "2 JSON-LD blocks have the type Organization");
            assertThat(hits.get(0).context()).isEqualTo("Luxe | Luxe - Home");
        }

        @Test
        @DisplayName("several images, and the sizes of each image, are no duplicate; the same image twice is one")
        void anArrayOfImages_isNoDuplicate() {
            Document images = page(og("og:image", "/a.jpg") + og("og:image:width", "1200") + og("og:image", "/b.jpg")
                    + og("og:image:width", "1200"));
            Document twice = page(og("og:image", "/a.jpg") + og("og:image", "/a.jpg"));

            assertThat(DuplicateTags.problems(images, List.of())).isEmpty();
            assertThat(texts(DuplicateTags.problems(twice, List.of()))).containsExactly("The page writes the og:image tag 2 times");
        }
    }

    @Nested
    class Mismatches {

        @Test
        @DisplayName("the simple-luxe agency: og:type website and a Product block")
        void aProductOfTypeWebsite_disagrees() {
            Document html = page(og("og:type", "website") + og("og:title", "Luxe - Europe")
                    + og("og:url", "https://luxe.example/agencies/luxe-europe")
                    + ld("{\"@type\":\"Product\",\"name\":\"Luxe - Europe\",\"url\":\"https://luxe.example/agencies/luxe-europe\"}"));

            List<Family.Hit> hits = MetadataMismatch.problems(html, blocks(html), AGENCY);

            assertThat(texts(hits)).containsExactly("The og:type tag is website, and the JSON-LD block is a Product");
            assertThat(hits.get(0).values()).containsEntry("problem", "typeMismatch").containsEntry("ogType", "website")
                    .containsEntry("type", "Product");
        }

        @Test
        @DisplayName("the luxe agency: og:type article and a WebPage block")
        void anArticleOfTypeWebPage_disagrees() {
            Document html = page(og("og:type", "article") + ld("{\"@type\":\"WebPage\",\"name\":\"Luxe - Europe\"}"));

            assertThat(texts(MetadataMismatch.problems(html, blocks(html), AGENCY)))
                    .containsExactly("The og:type tag is article, and the JSON-LD block is a WebPage");
        }

        @Test
        @DisplayName("a website with a WebPage, an Organization and a breadcrumb agrees")
        void aWebsiteWithAWebPage_agrees() {
            Document html = page(og("og:type", "website") + og("og:title", "Home | Luxe")
                    + ld("{\"@graph\":[{\"@type\":\"WebPage\",\"name\":\"Home\"},{\"@type\":\"Organization\",\"name\":\"Luxe SA\"},"
                    + "{\"@type\":\"BreadcrumbList\"}]}"));

            assertThat(MetadataMismatch.problems(html, blocks(html), HOME)).isEmpty();
        }

        @Test
        @DisplayName("a title and a headline that do not hold each other disagree")
        void twoTitles_disagree() {
            Document html = page(og("og:type", "article") + og("og:title", "Our pricing")
                    + ld("{\"@type\":\"Article\",\"headline\":\"Fees\"}"));

            List<Family.Hit> hits = MetadataMismatch.problems(html, blocks(html), HOME);

            assertThat(texts(hits)).containsExactly("The og:title tag and the headline of the JSON-LD Article differ");
            assertThat(hits.get(0).context()).isEqualTo("Our pricing ≠ Fees");
        }

        @Test
        @DisplayName("og:url, the canonical link and the url of the block disagree in pairs, whatever their host")
        void threeUrls_disagreeInPairs() {
            Document html = page(og("og:url", "https://luxe.example/agencies/luxe-europe")
                    + "<link rel='canonical' href='http://localhost/cms/render/live/en/agencies/luxe-asia.html'>"
                    + ld("{\"@type\":\"WebPage\",\"url\":\"http://localhost:8080/agencies/luxe-europe/\"}"));

            assertThat(texts(MetadataMismatch.problems(html, blocks(html), AGENCY))).containsExactly(
                    "The og:url and the canonical point to different pages",
                    "The canonical and the JSON-LD url point to different pages");
        }

        @Test
        @DisplayName("the preview URL of the page itself is left out of the comparison")
        void thePreviewOfThePage_isLeftOut() {
            Document html = page("<link rel='canonical' href='http://localhost/cms/render/default/en" + AGENCY + ".html'>"
                    + og("og:url", "https://luxe.example/agencies/luxe-europe"));

            assertThat(MetadataMismatch.problems(html, blocks(html), AGENCY)).isEmpty();
        }
    }

    @Nested
    class StructuredData {

        @Test
        @DisplayName("a Product with no offers breaks seo.structuredDataValid, worded with its type and its properties")
        void aThinProduct_isAnError() {
            List<Finding> found = run(AGENCY, ld("{\"@type\":\"Product\",\"name\":\"Luxe - Europe\"}"));

            assertThat(found).filteredOn(finding -> finding.ruleId().equals("seo.structuredDataValid")).singleElement()
                    .satisfies(finding -> {
                        assertThat(finding.text()).isEqualTo(
                                "The JSON-LD Product lacks one of the required properties offers, review, aggregateRating");
                        assertThat(finding.values()).containsEntry("problem", "missingProperties")
                                .containsEntry("type", "Product")
                                .containsEntry("properties", List.of("offers", "review", "aggregateRating"));
                    });
        }

        @Test
        @DisplayName("a page with no block, and a block that does not parse, give worded findings")
        void noBlock_andABrokenBlock() {
            assertThat(run(HOME, "")).filteredOn(finding -> finding.ruleId().equals("seo.structuredData"))
                    .extracting(Finding::text).containsExactly("The page outputs no JSON-LD block");
            assertThat(run(HOME, ld("{\"@type\": oops}"))).filteredOn(finding -> finding.ruleId().equals("seo.structuredDataValid"))
                    .singleElement().satisfies(finding -> {
                        assertThat(finding.text()).startsWith("A JSON-LD block does not parse at line 1: ");
                        assertThat(finding.values()).containsEntry("problem", "notParsed").containsEntry("line", 1);
                    });
        }

        @Test
        @DisplayName("the two new rules ship with the SEO subdomain, and report through the page check")
        void theNewRules_ship() {
            for (String id : List.of("seo.duplicateTags", "seo.metadataMismatch")) {
                assertThat(ContentRules.base().get(id).evaluator()).isEqualTo(id);
            }
            assertThat(run(AGENCY, og("og:type", "website") + og("og:type", "website")
                    + ld("{\"@type\":\"Product\",\"name\":\"A\",\"offers\":{}}")))
                    .extracting(Finding::ruleId).contains("seo.duplicateTags", "seo.metadataMismatch");
        }
    }
}
