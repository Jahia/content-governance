package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.ContentCheck.Scope;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.rules.ContentRule;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.json.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class GeoSiteChecksTest {

    private static final ContentRules RULES = ContentRules.base();
    private static final String BASE = "https://www.acme.com";
    private static final Function<String, JSONObject> NO_FETCH = siteKey -> {
        throw new AssertionError("the check fetched the files of " + siteKey + " though the input gave them");
    };

    private static ContentRule rule(String id) {
        return RULES.get(id);
    }

    /** What SiteFilesChecker gives for a site that serves robots.txt naming no AI crawler, and no llms.txt. */
    private static JSONObject files() {
        return new JSONObject().put("baseUrl", BASE)
                .put("robots", new JSONObject().put("status", 200).put("present", true).put("namedAiBotCount", 0))
                .put("llms", new JSONObject().put("status", 404).put("present", false));
    }

    private static CheckInput site(JSONObject files) {
        return CheckInput.site("acme").withFact(GeoSiteChecks.FILES, files);
    }

    private static List<Finding> check(String id, CheckInput input, Function<String, JSONObject> fetch) {
        return new GeoSiteChecks.Check(id, fetch).check(input, rule(id));
    }

    @Test
    @DisplayName("each check runs once per site, never on a page or a value")
    void scope_isTheSite() {
        GeoSiteChecks.IDS.forEach(id -> assertThat(new GeoSiteChecks.Check(id, NO_FETCH).scopes()).containsExactly(Scope.SITE));
    }

    @Test
    @DisplayName("a file the site does not serve gives one finding: the HTTP status, at the address of the file")
    void missingFile_givesTheStatusAndTheAddress() {
        assertThat(check(GeoSiteChecks.LLMS_PRESENT, site(files()), NO_FETCH)).singleElement().satisfies(finding -> {
            assertThat(finding.ruleId()).isEqualTo("geo.llmsPresent");
            assertThat(finding.text()).isEqualTo("404");
            assertThat(finding.context()).isEqualTo(BASE + "/llms.txt");
        });
        assertThat(check(GeoSiteChecks.ROBOTS_PRESENT, site(files()), NO_FETCH)).isEmpty();
    }

    @Test
    @DisplayName("robots.txt that names no AI crawler gives the count 0")
    void robotsNamingNoCrawler_givesZero() {
        assertThat(check(GeoSiteChecks.NAMED_IN_ROBOTS, site(files()), NO_FETCH)).singleElement()
                .satisfies(finding -> assertThat(finding.text()).isEqualTo("0"));

        JSONObject named = files();
        named.getJSONObject("robots").put("namedAiBotCount", 3);
        assertThat(check(GeoSiteChecks.NAMED_IN_ROBOTS, site(named), NO_FETCH)).isEmpty();
    }

    @Test
    @DisplayName("a fetch with no answer gives its error, since it has no status")
    void unansweredFetch_givesTheError() {
        JSONObject files = files().put("robots", new JSONObject().put("status", JSONObject.NULL).put("present", false)
                .put("error", "ConnectException"));

        assertThat(check(GeoSiteChecks.ROBOTS_PRESENT, site(files), NO_FETCH)).singleElement()
                .satisfies(finding -> assertThat(finding.text()).isEqualTo("ConnectException"));
    }

    @Test
    @DisplayName("without the fact, the checks of one input fetch the files of the site once")
    void noFact_fetchesOncePerInput() {
        AtomicInteger fetches = new AtomicInteger();
        Function<String, JSONObject> fetch = siteKey -> {
            assertThat(siteKey).isEqualTo("acme");
            fetches.incrementAndGet();
            return files();
        };
        CheckInput input = CheckInput.site("acme");

        GeoSiteChecks.IDS.forEach(id -> check(id, input, fetch));

        assertThat(fetches).hasValue(1);
        assertThat(check(GeoSiteChecks.LLMS_PRESENT, input, fetch)).hasSize(1);
    }

    @Test
    @DisplayName("a site whose address could not be read gives no finding")
    void noFiles_givesNoFinding() {
        assertThat(check(GeoSiteChecks.LLMS_PRESENT, CheckInput.site("acme"), siteKey -> null)).isEmpty();
    }
}
