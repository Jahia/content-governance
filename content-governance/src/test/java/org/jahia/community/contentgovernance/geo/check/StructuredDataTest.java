package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.jahia.services.content.JCRSessionWrapper;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The JSON-LD the drawer shows for a page, built from the content model, and one line of the coverage of the
 * dashboard. Gaps are the output: a required property with no source is reported, never filled from somewhere plausible.
 */
class StructuredDataTest {

    private static final String BASE = "https://acme.example";
    private static final String NEWS = "/sites/acme/contents/launch";

    private static JSONObject forNode(FakeRepository repo, String path, JSONObject overrides, String pageTitle)
            throws Exception {
        JCRSessionWrapper live = repo.session(FakeRepository.LIVE, Locale.ENGLISH);
        return StructuredData.forNode(live, path, base(), overrides, pageTitle);
    }

    private static String base() {
        return BASE;
    }

    private static Calendar date(int year, int month, int day) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, 12, 0);
        return c;
    }

    @Test
    void aNodeTheCallerCannotReadIsNotPublished() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            JSONObject out = forNode(repo, "/sites/acme/nothing", null, null);

            assertThat(out.getBoolean("published")).isFalse();
            assertThat(out.has("jsonLd")).isFalse();
        }
    }

    @Test
    void aTypeWithNoMappingOrMutedEmitsNothing() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            repo.live("/sites/acme/contents/list", "jnt:contentList");
            repo.live("/sites/acme/home", "jnt:page").prop("jcr:title", "Home");

            JSONObject list = forNode(repo, "/sites/acme/contents/list", null, null);
            JSONObject muted = forNode(repo, "/sites/acme/home", new JSONObject().put("jnt:page", "none"), null);

            assertThat(list.getBoolean("published")).isTrue();
            assertThat(list.getString("nodeType")).isEqualTo("jnt:contentList");
            assertThat(list.getBoolean("mapped")).isFalse();
            assertThat(muted.getBoolean("mapped")).isFalse();
        }
    }

    @Test
    void aNewsItemFillsTheArticleFromItsOwnPropertiesAndNamesTheirSources() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            FakeRepository.Node picture = repo.live("/sites/acme/files/launch.png", "jnt:file").url("/files/launch.png");
            repo.live(NEWS, "jnt:news").url("/news/launch.html")
                    .prop("jcr:title", "Launch day")
                    .prop("date", date(2026, 3, 4))
                    .prop("body", "<p>We <b>launched</b>\n  today.</p>")
                    .prop("image", new FakeRepository.Ref(picture.id(), true))
                    .prop("jcr:lastModified", date(2026, 3, 5));

            JSONObject out = forNode(repo, NEWS, null, "Launch day | Acme");

            assertThat(out.getString("schemaType")).isEqualTo("NewsArticle");
            JSONObject ld = out.getJSONObject("jsonLd");
            assertThat(ld.getString("@context")).isEqualTo("https://schema.org");
            assertThat(ld.getString("@type")).isEqualTo("NewsArticle");
            assertThat(ld.getString("url")).isEqualTo(BASE + "/news/launch.html");
            assertThat(ld.getString("headline")).isEqualTo("Launch day");
            assertThat(ld.getString("datePublished")).isEqualTo("2026-03-04");
            assertThat(ld.getString("dateModified")).isEqualTo("2026-03-05");
            assertThat(ld.getString("description")).as("markup stripped, spaces folded").isEqualTo("We launched today.");
            assertThat(ld.getString("image")).isEqualTo(BASE + "/files/launch.png");
            assertThat(ld.has("author")).isFalse();
            assertThat(out.getJSONArray("missing").length()).isZero();
            assertThat(out.getBoolean("valid")).isTrue();
            JSONArray sourced = out.getJSONArray("sourced");
            assertThat(sourced.getJSONObject(0).getString("property")).isEqualTo("headline");
            assertThat(sourced.getJSONObject(0).getString("from")).isEqualTo("jcr:title");
            // "Launch day | Acme" is the page saying the same thing with the template's suffix.
            assertThat(out.has("conflict")).isFalse();
        }
    }

    @Test
    void aGeneratedNameThatContradictsThePageIsReported() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            repo.live(NEWS, "jnt:news").prop("jcr:title", "Launch day").prop("date", date(2026, 3, 4));

            JSONObject out = forNode(repo, NEWS, null, "Quarterly results");

            JSONObject conflict = out.getJSONObject("conflict");
            assertThat(conflict.getString("property")).isEqualTo("headline");
            assertThat(conflict.getString("generated")).isEqualTo("Launch day");
            assertThat(conflict.getString("page")).isEqualTo("Quarterly results");
            // Without the page title nothing can be compared.
            assertThat(forNode(repo, NEWS, null, "").has("conflict")).isFalse();
            assertThat(forNode(repo, NEWS, null, null).has("conflict")).isFalse();
        }
    }

    @Test
    void aRequiredPropertyWithNoSourceIsAGapAndTheSnippetIsNotValid() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            repo.live("/sites/acme/contents/gig", "jnt:event").prop("jcr:title", "Gig");

            JSONObject out = forNode(repo, "/sites/acme/contents/gig", null, "Gig");

            assertThat(out.getString("schemaType")).isEqualTo("Event");
            assertThat(out.getJSONArray("missing").toList()).containsExactly("startDate", "location");
            assertThat(out.getBoolean("valid")).isFalse();
            assertThat(out.getJSONObject("jsonLd").getString("name")).isEqualTo("Gig");
        }
    }

    @Test
    void aPriceIsWrappedInAnOfferWithItsCurrency() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            repo.live("/sites/acme/contents/kettle", "acme:product").prop("jcr:title", "Kettle")
                    .prop("price", 39.9).prop("currency", "EUR").prop("photo", "/img/kettle.png")
                    .prop("manufacturer", "Acme");

            JSONObject out = forNode(repo, "/sites/acme/contents/kettle",
                    new JSONObject().put("acme:product", "Product"), null);

            JSONObject ld = out.getJSONObject("jsonLd");
            assertThat(ld.getString("@type")).isEqualTo("Product");
            JSONObject offer = ld.getJSONObject("offers");
            assertThat(offer.getString("@type")).isEqualTo("Offer");
            assertThat(offer.getString("price")).isEqualTo("39.9");
            assertThat(offer.getString("priceCurrency")).isEqualTo("EUR");
            assertThat(ld.has("price")).isFalse();
            assertThat(ld.getString("brand")).isEqualTo("Acme");
            assertThat(ld.getString("image")).isEqualTo("/img/kettle.png");
            assertThat(out.getBoolean("valid")).isTrue();
        }
    }

    @Test
    void aLongDescriptionIsCutAtThreeHundredAndTwentyCharacters() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            repo.live("/sites/acme/home", "jnt:page").prop("jcr:title", "Home").prop("description", "word ".repeat(100));

            String description = forNode(repo, "/sites/acme/home", null, null).getJSONObject("jsonLd")
                    .getString("description");

            assertThat(description).endsWith("…");
            assertThat(description.length()).isLessThanOrEqualTo(321);
        }
    }

    @Test
    void aBlankTextOrAnEmptyListFillsNothing() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            repo.live("/sites/acme/home", "jnt:page").prop("jcr:title", "  ").prop("label", "Home")
                    .prop("description", new String[0]);

            JSONObject out = forNode(repo, "/sites/acme/home", null, null);

            // jcr:title is the first source of name: declared but blank, it fills nothing, and the next source is
            // not tried.
            assertThat(out.getJSONArray("missing").toList()).containsExactly("name");
            assertThat(out.getJSONObject("jsonLd").has("description")).isFalse();
        }
    }

    @Test
    void aStoreHoldsItsAddressCoordinatesAndOpeningHours() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            repo.live("/sites/acme/contents/store", "acme:store").prop("jcr:title", "Acme Lyon")
                    .prop("streetAddress", "1 rue de la Paix").prop("addressLocality", "Lyon").prop("postalCode", "69001")
                    .prop("latitude", "45.76").prop("longitude", "4.83").prop("phone", "+33 4 00 00 00 00")
                    .prop("openingHours", new String[]{"{\"dayOfWeek\":\"Monday\",\"opens\":\"09:00\",\"closes\":\"18:00\"}",
                            "{\"dayOfWeek\":\"Sunday\",\"opens\":\"late\",\"closes\":\"18:00\"}"});

            JSONObject out = forNode(repo, "/sites/acme/contents/store",
                    new JSONObject().put("acme:store", "LocalBusiness"), null);

            JSONObject ld = out.getJSONObject("jsonLd");
            JSONObject address = ld.getJSONObject("address");
            assertThat(address.getString("@type")).isEqualTo("PostalAddress");
            assertThat(address.getString("streetAddress")).isEqualTo("1 rue de la Paix");
            assertThat(address.getString("postalCode")).isEqualTo("69001");
            JSONObject geo = ld.getJSONObject("geo");
            assertThat(geo.getDouble("latitude")).isEqualTo(45.76);
            assertThat(ld.getString("telephone")).isEqualTo("+33 4 00 00 00 00");
            JSONArray hours = ld.getJSONArray("openingHoursSpecification");
            assertThat(hours.length()).as("a malformed day is left out, not guessed").isEqualTo(1);
            assertThat(hours.getJSONObject(0).getString("dayOfWeek")).isEqualTo("Monday");
            assertThat(out.getBoolean("valid")).isTrue();
            JSONObject addressSource = null;
            for (int i = 0; i < out.getJSONArray("sourced").length(); i++) {
                JSONObject s = out.getJSONArray("sourced").getJSONObject(i);
                if ("address".equals(s.getString("property"))) {
                    addressSource = s;
                }
            }
            assertThat(addressSource.getString("from")).isEqualTo("streetAddress, addressLocality, postalCode");
        }
    }

    @Test
    void aReferenceToANodeTheCallerCannotReadIsLeftOut() throws Exception {
        try (FakeRepository repo = new FakeRepository().withPublicUrls()) {
            FakeRepository.Node a = repo.live("/sites/acme/files/a.png", "jnt:file").url("https://cdn.acme.example/a.png");
            repo.live(NEWS, "jnt:news").prop("jcr:title", "Launch").prop("date", date(2026, 1, 1))
                    .prop("images", new FakeRepository.Ref[]{new FakeRepository.Ref(a.id(), false),
                            new FakeRepository.Ref("gone", false)});

            JSONObject ld = forNode(repo, NEWS, null, null).getJSONObject("jsonLd");

            // An absolute url is kept as it is.
            assertThat(ld.getJSONArray("image").toList()).containsExactly("https://cdn.acme.example/a.png");
        }
    }

    @Test
    void typeRowSuggestsALocalBusinessFromAnAddressAndATelephoneAndListsTheGaps() {
        JSONObject row = StructuredData.typeRow("acme:office", 4, new JSONObject().put("acme:office", "Organization"),
                new java.util.LinkedHashSet<>(java.util.List.of("jcr:title", "address", "telephone")));

        assertThat(row.getString("schemaType")).isEqualTo("Organization");
        assertThat(row.getString("suggested")).isEqualTo("LocalBusiness");
        assertThat(row.getBoolean("complete")).isTrue();
        assertThat(row.getJSONArray("recommendedMissing").toList()).containsExactly("description", "image", "email");
    }
}
