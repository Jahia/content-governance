package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.ContentCheck.Scope;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class ScanSiteChecksTest {

    private static final ContentRules RULES = ContentRules.base();
    private static final Function<String, JSONObject> NO_READ = siteKey -> {
        throw new AssertionError("the check read the store of " + siteKey + " though the input gave the scan");
    };

    private static JSONObject page(String path, String title) {
        return new JSONObject().put("path", path).put("jcrPath", "/sites/acme/home" + path).put("title", title);
    }

    /** What ScanStore.read gives after a scan of a site with one problem in each report. */
    private static JSONObject scan() {
        return new JSONObject()
                .put("visibility", new JSONObject()
                        .put("findings", new JSONArray().put(page("/en/members.html", "Members").put("kind", "isolatedRestriction")))
                        .put("deliberate", new JSONArray().put(page("/en/intranet.html", "Intranet").put("kind", "gatedBranch"))))
                .put("links", new JSONObject()
                        .put("orphans", new JSONArray().put(page("/en/lost.html", "Lost")))
                        .put("weak", new JSONArray().put(page("/en/menu.html", "Menu"))))
                .put("vanity", new JSONObject()
                        .put("duplicates", new JSONArray().put(new JSONObject().put("url", "https://acme.com/promo")
                                .put("title", "Offers").put("language", "en").put("why", "duplicate")))
                        .put("canonical", new JSONArray().put(new JSONObject().put("url", "https://acme.com/en/offers.html")
                                .put("title", "Offers").put("language", "en").put("why", "elsewhere")))
                        .put("unresolvable", new JSONArray()))
                .put("freshness", new JSONObject().put("staleDays", 365).put("items", new JSONArray()
                        .put(page("/en/old.html", "Old").put("days", 400).put("modifiedOn", "2025-10-28"))
                        .put(page("/en/new.html", "New").put("days", 3))
                        .put(page("/en/undated.html", "Undated").put("days", JSONObject.NULL))))
                .put("sitemap", new JSONObject().put("present", true)
                        .put("missing", new JSONArray().put(page("/en/lost.html", "Lost")))
                        .put("unknown", new JSONArray().put(new JSONObject().put("path", "/en/gone.html")))
                        .put("redirects", new JSONArray()).put("noindexListed", new JSONArray()).put("staleDate", new JSONArray()))
                .put("llms", new JSONObject().put("stale", new JSONArray()
                        .put(new JSONObject().put("path", "/en/moved.html").put("title", "Moved").put("why", "addressChanged"))));
    }

    private static CheckResult result(String id, CheckInput input, Function<String, JSONObject> lastScan,
                                      Function<String, JSONObject> languages) {
        return new ScanSiteChecks.Check(id, lastScan, languages).result(input, RULES.get(id));
    }

    private static CheckResult result(String id, JSONObject scan) {
        return result(id, CheckInput.site("acme").withFact(ScanSiteChecks.SCAN, scan), NO_READ, NO_READ);
    }

    private static List<String> problems(CheckResult result) {
        return result.findings().stream().map(finding -> (String) finding.values().get(Finding.PROBLEM)).toList();
    }

    @Test
    @DisplayName("each check runs once per site, never on a page or a value, and each has a shipped rule")
    void scope_isTheSite() {
        ScanSiteChecks.IDS.forEach(id -> {
            assertThat(new ScanSiteChecks.Check(id, NO_READ, NO_READ).scopes()).containsExactly(Scope.SITE);
            assertThat(RULES.get(id).evaluator()).isEqualTo(id);
        });
    }

    @Test
    @DisplayName("a page that no visitor can read by mistake is a finding, a branch closed on purpose is not")
    void unreadablePages() {
        CheckResult result = result(ScanSiteChecks.PAGES_READABLE, scan());

        assertThat(result.passed()).isFalse();
        assertThat(result.values()).containsEntry(ScanSiteChecks.COUNT, 1);
        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.ruleId()).isEqualTo("geo.pagesReadable");
            assertThat(finding.text()).isEqualTo("Members");
            assertThat(finding.context()).isEqualTo("/en/members.html");
            assertThat(finding.values()).containsEntry(Finding.PROBLEM, "isolatedRestriction").containsEntry("title", "Members");
        });
    }

    @Test
    @DisplayName("a page that no page links to is a finding, a page that only a menu links to is not")
    void unlinkedPages() {
        assertThat(problems(result(ScanSiteChecks.PAGES_LINKED, scan()))).containsExactly("notLinked");
    }

    @Test
    @DisplayName("an extra address and a canonical tag that names another address are findings on the address")
    void addresses() {
        CheckResult result = result(ScanSiteChecks.ONE_ADDRESS, scan());

        assertThat(problems(result)).containsExactly("extraAddress", "canonicalElsewhere");
        assertThat(result.findings().get(0).text()).isEqualTo("https://acme.com/promo");
        assertThat(result.findings().get(0).values()).containsEntry("title", "Offers").containsEntry("language", "en");
    }

    @Test
    @DisplayName("content older than the maximum of the rule is a finding; content with no date is not")
    void staleContent() {
        CheckResult result = result(ScanSiteChecks.CONTENT_FRESH, scan());

        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.text()).isEqualTo("Old");
            assertThat(finding.values()).containsEntry("days", 400).containsEntry(Finding.PROBLEM, "staleContent");
        });
    }

    @Test
    @DisplayName("a sitemap that misses a published page and lists an unknown address gives one finding for each")
    void sitemapMismatch() {
        CheckResult result = result(ScanSiteChecks.SITEMAP_MATCHES, scan());

        assertThat(problems(result)).containsExactly("notInSitemap", "unknownInSitemap");
        assertThat(result.findings().get(1).values()).containsEntry("path", "/en/gone.html");
    }

    @Test
    @DisplayName("a site that serves no sitemap gives one finding with the HTTP status")
    void noSitemap() {
        JSONObject scan = scan().put("sitemap", new JSONObject().put("present", false).put("status", 404)
                .put("reason", "none").put("url", "https://acme.com/sitemap.xml"));

        assertThat(result(ScanSiteChecks.SITEMAP_MATCHES, scan).findings()).singleElement().satisfies(finding -> {
            assertThat(finding.text()).isEqualTo("404");
            assertThat(finding.context()).isEqualTo("https://acme.com/sitemap.xml");
            assertThat(finding.values()).containsEntry(Finding.PROBLEM, "noSitemap");
        });
    }

    @Test
    @DisplayName("a link of llms.txt to a page whose address changed is a finding")
    void llmsLinks() {
        assertThat(problems(result(ScanSiteChecks.LLMS_LINKS_PUBLISHED, scan()))).containsExactly("llmsLinkMoved");
    }

    @Test
    @DisplayName("a report that every page keeps gives a passed result with the count 0")
    void cleanReport_passes() {
        JSONObject scan = scan().put("links", new JSONObject().put("orphans", new JSONArray()));

        CheckResult result = result(ScanSiteChecks.PAGES_LINKED, scan);

        assertThat(result.passed()).isTrue();
        assertThat(result.values()).containsEntry(ScanSiteChecks.COUNT, 0);
    }

    @Test
    @DisplayName("a scan that stored no report for the rule gives no result, so the screen shows it as not checked")
    void scanWithoutTheReport_givesNoResult() {
        JSONObject scan = scan();
        scan.remove("visibility");

        assertThat(result(ScanSiteChecks.PAGES_READABLE, scan)).isNull();
    }

    @Test
    @DisplayName("without the fact, the checks of one input read the last scan once; with no scan, they give no result")
    void noFact_readsTheLastScanOnce() {
        AtomicInteger reads = new AtomicInteger();
        Function<String, JSONObject> lastScan = siteKey -> {
            assertThat(siteKey).isEqualTo("acme");
            reads.incrementAndGet();
            return scan();
        };
        CheckInput input = CheckInput.site("acme");

        ScanSiteChecks.IDS.stream().filter(id -> !id.equals(ScanSiteChecks.LANGUAGES_COVERED))
                .forEach(id -> assertThat(result(id, input, lastScan, NO_READ)).isNotNull());

        assertThat(reads).hasValue(1);
        assertThat(result(ScanSiteChecks.PAGES_LINKED, CheckInput.site("acme"), siteKey -> null, NO_READ)).isNull();
    }

    @Test
    @DisplayName("a language that translates less than the minimum of the rule is a finding, and needs no scan")
    void languagesBelowTheMinimum() {
        JSONObject languages = new JSONObject().put("rows", new JSONArray()
                .put(new JSONObject().put("language", "en").put("coverage", 100).put("missing", 0))
                .put(new JSONObject().put("language", "fr").put("coverage", 60).put("missing", 8)));

        CheckResult result = result(ScanSiteChecks.LANGUAGES_COVERED, CheckInput.site("acme"), NO_READ, siteKey -> languages);

        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.text()).isEqualTo("fr");
            assertThat(finding.values()).containsEntry("coverage", 60).containsEntry("missing", 8)
                    .containsEntry(Finding.PROBLEM, "languageCoverage");
        });
        assertThat(result(ScanSiteChecks.LANGUAGES_COVERED, CheckInput.site("acme"), NO_READ, siteKey -> null)).isNull();
    }
}
