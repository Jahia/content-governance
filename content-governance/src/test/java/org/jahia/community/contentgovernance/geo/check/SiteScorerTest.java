package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.site.SiteRules;
import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The site scan: one fetch per published page, folded into the aggregate the GEO dashboard reads, with the
 * reports stored beside it. The pages live in a repository in memory; the fetches, the guest visibility and the
 * scoring of one page are given, so the folding is what is pinned. The score of one page is a stand-in that
 * passes or fails four checks from the report the scan built, which is also how the shape of that report is
 * checked: it is the drawer's shape, so the site score and the page score cannot drift apart.
 */
class SiteScorerTest {

    private static final String SITE = "/sites/acme";
    private static final String BASE = "https://acme.example";

    private FakeRepository repo;
    private MockedStatic<ScanStore> store;
    private MockedStatic<SiteFilesChecker> files;
    private MockedStatic<GuestVisibility> guest;
    private MockedStatic<PageFetch> fetch;
    private MockedStatic<GeoScore> score;
    private MockedStatic<SitemapCheck> sitemap;
    private MockedStatic<PublishedMap> published;
    private MockedStatic<VanityUrls> vanity;
    private MockedStatic<Freshness> freshness;
    private MockedStatic<LlmsFreshness> llms;
    private MockedStatic<ContentRules> contentRules;

    /** What the guest sees of each page: absent is published and readable. */
    private final Map<String, JSONObject> visibility = new HashMap<>();
    /** What the one fetch of each url answers: status and body. */
    private final Map<String, Object[]> answers = new HashMap<>();
    /** The report built for each url, as the scan handed it to the scoring. */
    private final Map<String, JSONObject> reports = new LinkedHashMap<>();
    private final HtmlCheck pages = mock(HtmlCheck.class);
    private SiteScorer.Options options;

    @BeforeEach
    void setUp() {
        repo = new FakeRepository().withPublicUrls();
        repo.site("acme", "en", "zh_CN");
        store = mockStatic(ScanStore.class);
        store.when(() -> ScanStore.tryBeginRun(any(), any(), anyLong())).thenReturn(true);
        store.when(() -> ScanStore.read(any(), any())).thenReturn(new JSONObject());
        files = mockStatic(SiteFilesChecker.class);
        files.when(() -> SiteFilesChecker.check(any(), any(), anyInt(), anyInt())).thenReturn(new JSONObject()
                .put("robots", new JSONObject().put("present", true)
                        .put("rawBody", "User-agent: GPTBot\nDisallow: /sites/acme/private\n"))
                .put("llms", new JSONObject().put("rawBody", "# Acme")));
        guest = mockStatic(GuestVisibility.class);
        guest.when(() -> GuestVisibility.forPage(any(), any())).thenAnswer(inv -> visibility.getOrDefault(
                inv.<String>getArgument(0), new JSONObject().put("published", true).put("guestReadable", true)));
        fetch = mockStatic(PageFetch.class);
        fetch.when(() -> PageFetch.probe(any(), any(), any(), any(), anyInt(), anyInt(), any())).thenAnswer(inv -> {
            String url = inv.getArgument(0);
            Object[] answer = answers.getOrDefault(url, new Object[]{200, "<html><body>fine</body></html>"});
            JSONObject agent = new JSONObject().put("name", inv.<String>getArgument(2)).put("status", answer[0]);
            if (answer[1] != null) {
                inv.<Consumer<String>>getArgument(6).accept((String) answer[1]);
                agent.put("html", new JSONObject().put("words", 120)
                        .put("canonicalHref", answer.length > 2 ? answer[2] : ""));
            }
            return agent;
        });
        score = mockStatic(GeoScore.class);
        score.when(() -> GeoScore.compute(any(), any())).thenAnswer(inv -> {
            JSONObject report = inv.getArgument(0);
            reports.put(report.optString("url", "none"), report);
            return standIn(report);
        });
        sitemap = mockStatic(SitemapCheck.class);
        sitemap.when(() -> SitemapCheck.check(any(), any(), any(), anyInt(), anyInt())).thenReturn(new JSONObject()
                .put("present", true).put("missing", new JSONArray().put(new JSONObject().put("path", "/sites/acme/news/one.html"))));
        // Not CALLS_REAL_METHODS: stubbing would run the real methods with null arguments and open sessions.
        published = mockStatic(PublishedMap.class);
        published.when(() -> PublishedMap.pathOf(any())).thenCallRealMethod();
        published.when(() -> PublishedMap.sectionOf(any(), any())).thenCallRealMethod();
        published.when(() -> PublishedMap.forSite(any(), any())).thenReturn(new LinkedHashMap<>());
        published.when(() -> PublishedMap.homePath(any())).thenReturn(SITE + "/home");
        vanity = mockStatic(VanityUrls.class);
        vanity.when(() -> VanityUrls.check(any(), any())).thenReturn(new JSONObject().put("agrees", true));
        freshness = mockStatic(Freshness.class);
        freshness.when(() -> Freshness.check(any(), any(), any(), anyInt())).thenReturn(new JSONObject());
        llms = mockStatic(LlmsFreshness.class);
        llms.when(() -> LlmsFreshness.check(nullable(String.class), any(), any(), any())).thenReturn(new JSONObject());
        ContentRules shipped = ContentRules.base();
        contentRules = mockStatic(ContentRules.class, CALLS_REAL_METHODS);
        contentRules.when(() -> ContentRules.forPath(any())).thenReturn(shipped);
        // The page check service finds a title problem in every page whose HTML says "untitled".
        when(pages.findings(any(), any(), any(), any(Document.class), any())).thenAnswer(inv -> {
            Document html = inv.getArgument(3);
            return html.text().contains("untitled")
                    ? List.of(new Finding("seo.title", "serious", "no title", null), new Finding("seo.title", "serious", "x", null))
                    : List.of();
        });
        options = new SiteScorer.Options();
        options.publicBaseUrl = BASE + "/";
        options.setPages(pages);
    }

    @AfterEach
    void tearDown() {
        for (MockedStatic<?> m : new MockedStatic<?>[]{contentRules, llms, freshness, vanity, published, sitemap, score,
                fetch, guest, files, store}) {
            m.close();
        }
        repo.close();
    }

    /**
     * Four checks from the report: readable by guest (critical), answered 200 (critical), no SEO finding
     * (advisory), and the check that needs two agents, which the site scan must drop.
     */
    private static JSONObject standIn(JSONObject report) {
        boolean readable = report.getJSONObject("visibility").optBoolean("guestReadable", true);
        boolean answered = report.getInt("blockedCount") == 0 && report.getInt("unreachableCount") == 0;
        JSONArray found = report.optJSONArray(GeoScore.PAGE_FINDINGS);
        boolean clean = found != null && found.length() == 0;
        return new JSONObject().put("checks", new JSONArray()
                .put(check("guestReadable", "access.guest", readable, "critical"))
                .put(check("status200", "access.status", answered, "critical"))
                .put(check("seoClean", "seo.title", clean, "advisory"))
                .put(check("sameContentForCrawlers", "content.same", false, "critical")));
    }

    private static JSONObject check(String id, String rule, boolean passed, String severity) {
        return new JSONObject().put("id", id).put("rule", rule).put("passed", passed).put("severity", severity);
    }

    private FakeRepository.Node page(String path, String template) {
        return repo.live(path, "jnt:page").prop("jcr:title", path.substring(path.lastIndexOf('/') + 1).toUpperCase())
                .prop("j:templateName", template).url(path + ".html");
    }

    private JSONObject finished() {
        ArgumentCaptor<JSONObject> aggregate = ArgumentCaptor.forClass(JSONObject.class);
        store.verify(() -> ScanStore.finishRun(eq(SITE), eq("en"), aggregate.capture(), any()));
        return aggregate.getValue();
    }

    private JSONArray failures() {
        ArgumentCaptor<JSONArray> failures = ArgumentCaptor.forClass(JSONArray.class);
        store.verify(() -> ScanStore.finishRun(eq(SITE), eq("en"), any(), failures.capture()));
        return failures.getValue();
    }

    @Test
    void aScanNeedsThePageCheckService() {
        SiteScorer.Options none = new SiteScorer.Options();

        assertThatThrownBy(() -> SiteScorer.scan(SITE, "en", none)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aScanAlreadyRunningForTheSiteAndLanguageIsRefusedBeforeAnyFetch() {
        page(SITE + "/home", "home");
        store.when(() -> ScanStore.tryBeginRun(any(), any(), anyLong())).thenReturn(false);

        assertThatThrownBy(() -> SiteScorer.scan(SITE, "en", options)).isInstanceOf(ScanInProgressException.class);
        files.verify(() -> SiteFilesChecker.check(eq(BASE), any(), anyInt(), anyInt()), never());
        store.verify(() -> ScanStore.finishRun(any(), any(), any(), any()), never());
    }

    @Test
    void anEmptySiteScoresNothingAndSaysSoWithoutDividingByZero() throws Exception {
        JSONObject aggregate = SiteScorer.scan(SITE, "en", options);

        assertThat(aggregate.getInt("pages")).isZero();
        assertThat(aggregate.getInt("scored")).isZero();
        assertThat(aggregate.getInt("percent")).isZero();
        assertThat(aggregate.getBoolean("truncated")).isFalse();
        assertThat(aggregate.getJSONArray("sections").length()).isZero();
        assertThat(aggregate.getJSONArray("templates").length()).isZero();
        store.verify(() -> ScanStore.tryBeginRun(SITE, "en", 0L));
        store.verify(() -> ScanStore.finishRun(eq(SITE), eq("en"), eq(aggregate), any()));
        assertThat(finished()).isSameAs(aggregate);
    }

    @Test
    void everyPublishedPageIsFoldedIntoTheAggregateTheDashboardReads() throws Exception {
        page(SITE + "/home", "home");
        page(SITE + "/home/about", "article");
        page(SITE + "/home/untitled", "article");
        page(SITE + "/news/one", "article");
        page(SITE + "/home/gone", "article");
        // A guest cannot open news/one, and home/gone is not published.
        visibility.put(SITE + "/news/one", new JSONObject().put("published", true).put("guestReadable", false));
        visibility.put(SITE + "/home/gone", new JSONObject().put("published", false));
        answers.put(BASE + SITE + "/home/untitled.html", new Object[]{200, "<title></title><p>untitled</p>"});
        answers.put(BASE + SITE + "/home/about.html", new Object[]{403, null});

        JSONObject aggregate = SiteScorer.scan(SITE, "en", options);

        assertThat(aggregate.getInt("pages")).isEqualTo(5);
        assertThat(aggregate.getInt("scored")).isEqualTo(4);
        assertThat(aggregate.getInt("unreadable")).isEqualTo(1);
        // about answered 403, news/one could not be read: the two pages with a critical failure.
        assertThat(aggregate.getInt("criticalPages")).isEqualTo(2);
        // 3 checks a page (the multi-agent one dropped): home 3, about 1 (readable only), untitled 2, news/one 0.
        assertThat(aggregate.getInt("percent")).isEqualTo(50);
        assertThat(aggregate.getBoolean("truncated")).isFalse();
        JSONObject failCounts = aggregate.getJSONObject("failCounts");
        assertThat(failCounts.toMap()).containsOnly(
                Map.entry("guestReadable", 1), Map.entry("status200", 2), Map.entry("seoClean", 3));
        assertThat(aggregate.getJSONObject("severities").toMap()).containsOnly(
                Map.entry("guestReadable", "critical"), Map.entry("status200", "critical"), Map.entry("seoClean", "advisory"));
        assertThat(aggregate.getJSONObject("rules").getString("seoClean")).isEqualTo("seo.title");

        JSONArray sections = aggregate.getJSONArray("sections");
        assertThat(sections.getJSONObject(0).getString("section")).isEqualTo("home");
        assertThat(sections.getJSONObject(0).getInt("pages")).isEqualTo(3);
        assertThat(sections.getJSONObject(0).getInt("percent")).isEqualTo(67);
        assertThat(sections.getJSONObject(1).getString("section")).isEqualTo("news");
        assertThat(sections.getJSONObject(1).getInt("percent")).isZero();

        JSONArray templates = aggregate.getJSONArray("templates");
        assertThat(templates.getJSONObject(0).getString("template")).isEqualTo("article");
        assertThat(templates.getJSONObject(0).getInt("pages")).isEqualTo(3);
        assertThat(templates.getJSONObject(0).getJSONArray("fromTemplate").getJSONObject(0).getString("check"))
                .isEqualTo("seoClean");

        // Only the pages that failed something, with what the worst-pages table shows.
        JSONArray failures = failures();
        assertThat(failures.length()).isEqualTo(3);
        JSONObject about = failures.getJSONObject(0);
        assertThat(about.getString("path")).isEqualTo(SITE + "/home/about");
        assertThat(about.getString("title")).isEqualTo("ABOUT");
        assertThat(about.getString("template")).isEqualTo("article");
        assertThat(about.getInt("passed")).isEqualTo(1);
        assertThat(about.getInt("total")).isEqualTo(3);
        assertThat(about.getInt("critical")).isEqualTo(1);
        assertThat(about.getJSONArray("failed").toList()).containsExactly("status200", "seoClean");

        store.verify(() -> ScanStore.tryBeginRun(SITE, "en", 5L));
        store.verify(() -> ScanStore.progress(SITE, "en", 5L));
    }

    @Test
    void theReportOfEachPageHasTheDrawerShape() throws Exception {
        page(SITE + "/home", "home");
        page(SITE + "/home/about", "article");
        page(SITE + "/private/area", "article");
        page(SITE + "/news/one", "article");
        page(SITE + "/home/down", "article");
        visibility.put(SITE + "/news/one", new JSONObject().put("published", true).put("guestReadable", false));
        answers.put(BASE + SITE + "/home/about.html", new Object[]{403, null});
        answers.put(BASE + SITE + "/home/down.html", new Object[]{0, null});

        SiteScorer.scan(SITE, "en", options);

        JSONObject home = reports.get(BASE + SITE + "/home.html");
        assertThat(home.getBoolean("published")).isTrue();
        assertThat(home.getJSONArray("agents").getJSONObject(0).getString("name")).isEqualTo("GPTBot");
        assertThat(home.getInt("controlWords")).isEqualTo(120);
        assertThat(home.getInt("blockedCount")).isZero();
        assertThat(home.getInt("unreachableCount")).isZero();
        assertThat(home.getInt("blockedButAllowedCount")).isZero();
        assertThat(home.getInt("reachableButDisallowedCount")).isZero();
        assertThat(home.getJSONObject("siteFiles").has("robots")).isTrue();
        assertThat(home.getJSONArray(GeoScore.PAGE_FINDINGS).length()).isZero();
        // robots.txt disallows /private for GPTBot, and the page answered 200 all the same.
        assertThat(reports.get(BASE + SITE + "/private/area.html").getInt("reachableButDisallowedCount")).isEqualTo(1);
        // A refusal is a block, and robots.txt allowed it: the two disagree the other way round.
        JSONObject about = reports.get(BASE + SITE + "/home/about.html");
        assertThat(about.getInt("blockedCount")).isEqualTo(1);
        assertThat(about.getInt("unreachableCount")).isZero();
        assertThat(about.getInt("reachableButDisallowedCount")).isEqualTo(1);
        assertThat(about.getInt("controlWords")).isZero();
        assertThat(about.has(GeoScore.PAGE_FINDINGS)).as("no HTML: the SEO checks fail").isFalse();
        // No HTTP answer is unreachable, not a refusal.
        JSONObject down = reports.get(BASE + SITE + "/home/down.html");
        assertThat(down.getInt("blockedCount")).isZero();
        assertThat(down.getInt("unreachableCount")).isEqualTo(1);
        // A page a guest cannot open is not fetched at all.
        JSONObject closed = reports.get(BASE + SITE + "/news/one.html");
        assertThat(closed.getJSONArray("agents").getJSONObject(0).isNull("status")).isTrue();
        assertThat(closed.getInt("unreachableCount")).isEqualTo(1);
        assertThat(closed.getInt("reachableButDisallowedCount")).isZero();
        fetch.verify(() -> PageFetch.probe(eq(BASE + SITE + "/news/one.html"), any(), any(), any(), anyInt(), anyInt(),
                any()), never());
        fetch.verify(() -> PageFetch.probe(eq(BASE + SITE + "/home.html"), eq(BASE), eq("GPTBot"), anyString(),
                eq(8000), eq(1_500_000), any()));
    }

    @Test
    void theReportsBesideTheScoreAreStoredFromWhatTheWalkSaw() throws Exception {
        page(SITE + "/home", "home");
        page(SITE + "/news/one", "article");
        answers.put(BASE + SITE + "/home.html", new Object[]{200, "<p>home</p>", "https://acme.example/home"});
        store.when(() -> ScanStore.read(SITE, "en")).thenReturn(new JSONObject().put("staleDays", 30));
        repo.get(FakeRepository.LIVE, SITE).mixin("jmix:llms").prop("j:llms", "# Acme stored");

        SiteScorer.scan(SITE, "en", options);

        store.verify(() -> ScanStore.saveSitemap(eq(SITE), eq("en"), any()));
        store.verify(() -> ScanStore.saveLinks(eq(SITE), eq("en"), any()));
        store.verify(() -> ScanStore.saveVanity(eq(SITE), eq("en"), any()));
        store.verify(() -> ScanStore.saveFreshness(eq(SITE), eq("en"), any(), eq(30)));
        freshness.verify(() -> Freshness.check(SITE, "en", BASE, 30));
        store.verify(() -> ScanStore.saveLlms(eq(SITE), eq("en"), any()));
        // The site's own stored llms.txt is the one checked, not the one fetched over HTTP.
        llms.verify(() -> LlmsFreshness.check(eq("# Acme stored"), any(), eq(SITE), eq(BASE)));
        // Every fetched page records its canonical, an absent one as empty.
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> canonicals = ArgumentCaptor.forClass(Map.class);
        vanity.verify(() -> VanityUrls.check(eq(SITE), canonicals.capture()));
        assertThat(canonicals.getValue()).containsOnly(
                Map.entry(SITE + "/home.html", "https://acme.example/home"),
                Map.entry(SITE + "/news/one.html", ""));
    }

    @Test
    void aSiteWithNoStoredLlmsFileHasTheFetchedOneCheckedAndTheDefaultThreshold() throws Exception {
        page(SITE + "/home", "home");

        SiteScorer.scan(SITE, "en", options);

        llms.verify(() -> LlmsFreshness.check(eq("# Acme"), any(), eq(SITE), eq(BASE)));
        freshness.verify(() -> Freshness.check(SITE, "en", BASE, Freshness.DEFAULT_STALE_DAYS));
    }

    @Test
    void aReportThatFailsCostsNeitherTheOthersNorTheScan() throws Exception {
        page(SITE + "/home", "home");
        sitemap.when(() -> SitemapCheck.check(any(), any(), any(), anyInt(), anyInt()))
                .thenThrow(new IllegalStateException("no sitemap"));
        vanity.when(() -> VanityUrls.check(any(), any())).thenThrow(new IllegalStateException("no vanity"));

        JSONObject aggregate = SiteScorer.scan(SITE, "en", options);

        assertThat(aggregate.getInt("scored")).isEqualTo(1);
        store.verify(() -> ScanStore.saveSitemap(any(), any(), any()), never());
        store.verify(() -> ScanStore.saveVanity(any(), any(), any()), never());
        store.verify(() -> ScanStore.saveLinks(eq(SITE), eq("en"), any()));
        store.verify(() -> ScanStore.saveFreshness(any(), any(), any(), anyInt()));
        store.verify(() -> ScanStore.finishRun(eq(SITE), eq("en"), any(), any()));
    }

    @Test
    void aPageThatCannotBeScoredIsSkippedAndTheOthersStillCount() throws Exception {
        page(SITE + "/home", "home");
        page(SITE + "/home/broken", "article");
        guest.when(() -> GuestVisibility.forPage(eq(SITE + "/home/broken"), any()))
                .thenThrow(new IllegalStateException("broken"));

        JSONObject aggregate = SiteScorer.scan(SITE, "en", options);

        assertThat(aggregate.getInt("pages")).isEqualTo(2);
        assertThat(aggregate.getInt("scored")).isEqualTo(1);
    }

    @Test
    void theSiteRulesRunOnceOnTheFilesTheScanFetchedAndTheirFailureCostsNothing() throws Exception {
        page(SITE + "/home", "home");
        SiteRules siteRules = mock(SiteRules.class);
        when(siteRules.run(any(), any())).thenThrow(new IllegalStateException("rules down"));
        options.setSiteRules(siteRules);

        JSONObject aggregate = SiteScorer.scan(SITE, "en", options);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> facts = ArgumentCaptor.forClass(Map.class);
        verify(siteRules, times(1)).run(eq("acme"), facts.capture());
        assertThat(((JSONObject) facts.getValue().get(GeoSiteChecks.FILES)).has("robots")).isTrue();
        assertThat(aggregate.getInt("scored")).isEqualTo(1);
    }

    @Test
    void progressIsWrittenEveryTwentyFivePagesAndTheCapMarksTheScanTruncated() throws Exception {
        for (int i = 0; i < 30; i++) {
            page(SITE + "/home/p" + i, "article");
        }
        visibility.put(SITE + "/home/p3", new JSONObject().put("published", false));
        options.maxPages = 26;

        JSONObject aggregate = SiteScorer.scan(SITE, "en", options);

        assertThat(aggregate.getInt("pages")).isEqualTo(26);
        assertThat(aggregate.getBoolean("truncated")).isTrue();
        // How far through the list, not how many scored: the unpublished page still moves it.
        store.verify(() -> ScanStore.progress(SITE, "en", 25L));
        store.verify(() -> ScanStore.progress(SITE, "en", 26L));
    }

    @Test
    void aScopeScansThatPageAndWhatIsUnderIt() throws Exception {
        page(SITE + "/home", "home");
        page(SITE + "/home/news", "list");
        page(SITE + "/home/news/one", "article");
        page(SITE + "/home/about", "article");
        options.scope = " " + SITE + "/home/news ";

        JSONObject aggregate = SiteScorer.scan(SITE, "en", options);

        assertThat(aggregate.getInt("pages")).isEqualTo(2);
        assertThat(reports).containsOnlyKeys(BASE + SITE + "/home/news.html", BASE + SITE + "/home/news/one.html");
    }

    @Test
    void aChineseSiteIsListedInTheLocaleOfItsJahiaLanguage() throws Exception {
        page(SITE + "/home", "home");
        store.when(() -> ScanStore.finishRun(any(), any(), any(), any())).thenAnswer(inv -> null);

        JSONObject aggregate = SiteScorer.scan(SITE, "zh_CN", options);

        assertThat(aggregate.getInt("pages")).isEqualTo(1);
        // Locales.of, never Locale.forLanguageTag: the latter opens the live session in the empty locale.
        assertThat(repo.sessions()).contains("live/zh_CN").doesNotContain("live/");
        guest.verify(() -> GuestVisibility.forPage(SITE + "/home", "zh_CN"));
    }

    @Test
    void withNoConfiguredBaseTheSiteDerivesItsOwn() throws Exception {
        page(SITE + "/home", "home");
        repo.get(FakeRepository.LIVE, SITE).serverName("www.acme.com");
        options.publicBaseUrl = "  ";

        SiteScorer.scan(SITE, "en", options);

        files.verify(() -> SiteFilesChecker.check(eq("https://www.acme.com"), eq("/"), anyInt(), anyInt()));
    }

    @Test
    void aPageWithAFindingOfTheServiceIsScoredOnItsRuleIdsOnce() throws Exception {
        page(SITE + "/home/untitled", "article");
        answers.put(BASE + SITE + "/home/untitled.html", new Object[]{200, "<p>untitled</p>"});

        SiteScorer.scan(SITE, "en", options);

        JSONArray found = reports.get(BASE + SITE + "/home/untitled.html").getJSONArray(GeoScore.PAGE_FINDINGS);
        assertThat(found.toList()).containsExactly("seo.title");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<String>> rules = ArgumentCaptor.forClass(Set.class);
        verify(pages).findings(any(), eq(SITE + "/home/untitled"), eq("en"), any(Document.class), rules.capture());
        assertThat(rules.getValue()).isEqualTo(GeoScore.PAGE_RULES);
    }

    @Test
    void theFailuresKeptAreCappedAtFiveHundred() throws Exception {
        List<String> paths = new ArrayList<>();
        for (int i = 0; i < 501; i++) {
            paths.add(SITE + "/home/p" + i);
            page(SITE + "/home/p" + i, "article");
        }
        options.maxPages = 1000;
        // Every page fails the SEO check of the stand-in: no finding list comes from an empty HTML.
        for (String p : paths) {
            answers.put(BASE + p + ".html", new Object[]{200, null});
        }

        JSONObject aggregate = SiteScorer.scan(SITE, "en", options);

        assertThat(aggregate.getInt("scored")).isEqualTo(501);
        assertThat(failures().length()).isEqualTo(500);
    }
}
