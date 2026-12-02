package org.jahia.community.contentgovernance.geo.servlet;

import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.geo.check.AiCrawlers;
import org.jahia.community.contentgovernance.geo.check.GeoScore;
import org.jahia.community.contentgovernance.geo.check.GuestVisibility;
import org.jahia.community.contentgovernance.geo.check.Languages;
import org.jahia.community.contentgovernance.geo.check.ScanStore;
import org.jahia.community.contentgovernance.geo.check.SiteFilesChecker;
import org.jahia.community.contentgovernance.geo.check.StructuredData;
import org.jahia.community.contentgovernance.geo.config.GeoReadinessConfigService;
import org.jahia.community.contentgovernance.geo.util.FetchGuard;
import org.jahia.community.contentgovernance.geo.util.PublicUrls;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.settings.Features;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import javax.jcr.PathNotFoundException;
import javax.jcr.RepositoryException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

/**
 * GEO-16, the crawler check of the drawer: who may run it, how it is metered, and what the report says when
 * robots.txt and the answers of the crawlers disagree.
 *
 * <p>The agents fetch the page on threads of the servlet's own pool, where a static mock does not reach, so the
 * page is served by a local HTTP server that answers each user agent its own way, and PUBLIC_BASE_URL points the
 * fetch guard at it, as an operator does for a site that answers on localhost only.</p>
 */
class CrawlerCheckServletTest {

    private static final String HOME = "<html><head><title>Home</title></head><body><h1>Home</h1>"
            + "<p>Acme makes anvils for every kind of coyote.</p></body></html>";
    /** Four agents: the control, one the file disallows, one the file allows, and one nobody reached. */
    private static final String AGENTS = "Browser (control)|Mozilla/5.0, GPTBot|GPTBot/1.2 ,ClaudeBot|ClaudeBot/1.0,"
            + "PerplexityBot|PerplexityBot/1.0,no pipe here";

    private final GeoReadinessConfigService config = mock(GeoReadinessConfigService.class);
    private final HtmlCheck pages = mock(HtmlCheck.class);
    private final CrawlerCheckServlet servlet = new CrawlerCheckServlet(config, pages);
    private final ContentRules rules = mock(ContentRules.class);

    private SiteFixture repo;
    private MockedStatic<PublicUrls> urls;
    private MockedStatic<SiteFilesChecker> siteFiles;
    private MockedStatic<GuestVisibility> visibility;
    private MockedStatic<ContentRules> contentRules;
    private MockedStatic<GeoScore> scores;
    private MockedStatic<ScanStore> store;
    private MockedStatic<Languages> languages;
    private MockedStatic<StructuredData> structuredData;
    private final List<String> fetched = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean siteDown;
    private HttpServer server;
    private final ExecutorService serverThreads = Executors.newCachedThreadPool();
    private String base;
    private String url;

    @BeforeEach
    void setUp() throws RepositoryException, IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::serve);
        server.setExecutor(serverThreads);
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        url = base + "/home?ref=1";
        FetchGuard.trustBase(base);

        repo = new SiteFixture();
        urls = mockStatic(PublicUrls.class);
        siteFiles = mockStatic(SiteFilesChecker.class);
        visibility = mockStatic(GuestVisibility.class);
        contentRules = mockStatic(ContentRules.class);
        scores = mockStatic(GeoScore.class);
        store = mockStatic(ScanStore.class);
        languages = mockStatic(Languages.class);
        structuredData = mockStatic(StructuredData.class);

        when(config.getRateWindowMs()).thenReturn(600_000L);
        when(config.getRateMaxCalls()).thenReturn(20);
        when(config.getFetchTimeoutMs()).thenReturn(4000);
        when(config.getMaxBodyBytes()).thenReturn(800_000);
        when(config.getPublicBaseUrl()).thenReturn(base);
        when(config.getCrawlerAgents()).thenReturn(AGENTS);

        urls.when(() -> PublicUrls.forNode(eq(repo.page), any(), any(), eq(base))).thenReturn(url);
        urls.when(() -> PublicUrls.base(eq(repo.page), any(), eq(base))).thenReturn(base);
        siteFiles.when(() -> SiteFilesChecker.check(anyString(), anyString(), anyInt(), anyInt()))
                .thenReturn(new JSONObject().put("robots", new JSONObject().put("present", true)
                        .put("rawBody", "User-agent: GPTBot\nDisallow: /\n" + "#".repeat(5000))));
        contentRules.when(() -> ContentRules.forPath(SiteFixture.PAGE)).thenReturn(rules);
        scores.when(() -> GeoScore.compute(any(), eq(rules))).thenReturn(new JSONObject().put("percent", 70)
                .put("checks", new JSONArray().put(new JSONObject().put("id", "robots").put("passed", false))));
        visibility.when(() -> GuestVisibility.forPage(SiteFixture.PAGE, "en")).thenReturn(new JSONObject().put("visible", true));
        structuredData.when(() -> StructuredData.forNode(any(), any(), any(), any(), any()))
                .thenReturn(new JSONObject().put("jsonLd", "{}"));
    }

    @AfterEach
    void tearDown() {
        for (AutoCloseable c : new AutoCloseable[] {structuredData, languages, store, scores, contentRules, visibility,
                siteFiles, urls}) {
            try {
                c.close();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        repo.close();
        FetchGuard.trustBase("");
        server.stop(0);
        serverThreads.shutdownNow();
    }

    /**
     * What each agent of {@link #AGENTS} gets from the site: the control and GPTBot read the page, a firewall
     * refuses ClaudeBot, and the connection of PerplexityBot drops before any answer.
     */
    private void serve(HttpExchange exchange) throws IOException {
        String agent = exchange.getRequestHeaders().getFirst("User-Agent");
        fetched.add(agent + " " + exchange.getRequestURI());
        if (agent.startsWith("PerplexityBot")) {
            exchange.close();
            return;
        }
        int status = siteDown ? 503 : agent.startsWith("ClaudeBot") ? 403 : 200;
        byte[] body = (status == 200 ? (agent.startsWith("GPTBot") ? "<html><title>Bot</title></html>" : HOME)
                : "refused").getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static JSONObject ask() {
        return new JSONObject().put("path", SiteFixture.PAGE).put("language", "en");
    }

    private Exchange post(JSONObject body) {
        Exchange e = Exchange.post(body);
        servlet.doPost(e.req, e.resp);
        return e;
    }

    private static JSONObject agent(JSONObject report, String name) {
        JSONArray agents = report.getJSONArray("agents");
        for (int i = 0; i < agents.length(); i++) {
            if (name.equals(agents.getJSONObject(i).getString("name"))) {
                return agents.getJSONObject(i);
            }
        }
        throw new AssertionError("no agent " + name);
    }

    @Nested
    class TheListOfAgents {

        private Exchange get() {
            Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en");
            servlet.doGet(e.req, e.resp);
            return e;
        }

        @Test
        void aPublisherReadsTheConfiguredAgentsInTheirOrder() {
            repo.grant("publish");

            JSONObject answer = get().json();

            assertThat(answer.getBoolean("enabled")).isTrue();
            // A pair without a pipe is ignored, and each name is trimmed.
            assertThat(answer.getJSONArray("agents").toList())
                    .containsExactly("Browser (control)", "GPTBot", "ClaudeBot", "PerplexityBot");
        }

        @Test
        void withNoConfiguredAgentsTheBuiltInListIsRead() {
            repo.grant("publish");
            when(config.getCrawlerAgents()).thenReturn("  ");

            JSONArray agents = get().json().getJSONArray("agents");

            assertThat(agents.toList()).containsExactlyElementsOf(AiCrawlers.userAgents().keySet());
            assertThat(agents.getString(0)).isEqualTo(AiCrawlers.CONTROL_NAME);
        }

        @Test
        void aConfigurationWithNoPairFallsBackToTheBuiltInList() {
            repo.grant("publish");
            when(config.getCrawlerAgents()).thenReturn("nonsense,|leading pipe");

            assertThat(get().json().getJSONArray("agents").toList())
                    .containsExactlyElementsOf(AiCrawlers.userAgents().keySet());
        }

        @Test
        void anEditorWithoutPublishCannotReadTheList() {
            // JAHIA-SEC-432: the list says which user agents the site treats as crawlers.
            Exchange e = get();

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.json().has("agents")).isFalse();
        }

        @Test
        void theGuestIsRefused401() {
            repo.asGuest().grant("publish");

            assertThat(get().status()).isEqualTo(401);
        }
    }

    @Nested
    class TheGate {

        @Test
        void theGuestIsRefused401() {
            repo.asGuest();

            assertThat(post(ask()).status()).isEqualTo(401);
            assertThat(fetched).isEmpty();
        }

        @Test
        void aCrossSiteCallIsRefused403() {
            Exchange e = Exchange.post(ask()).header("Sec-Fetch-Site", "cross-site");

            servlet.doPost(e.req, e.resp);

            assertThat(e.status()).isEqualTo(403);
            assertThat(fetched).isEmpty();
        }

        @Test
        void aFormPostIsRefused400AndSpendsNoBudget() {
            when(config.getRateMaxCalls()).thenReturn(1);
            Exchange form = Exchange.post("text/plain", ask().toString());
            servlet.doPost(form.req, form.resp);

            assertThat(form.status()).isEqualTo(400);
            assertThat(post(ask()).status()).isEqualTo(200);
        }

        @Test
        void aMalformedBodySpendsTheBudgetAllTheSame() {
            // Metered before the body is read, so a flood of malformed bodies is not refused for free.
            when(config.getRateMaxCalls()).thenReturn(1);
            Exchange malformed = Exchange.post("application/json", "{not json");
            servlet.doPost(malformed.req, malformed.resp);

            assertThat(malformed.status()).isEqualTo(400);
            assertThat(malformed.error()).isEqualTo("malformed body");
            Exchange e = post(ask());
            assertThat(e.status()).isEqualTo(429);
            assertThat(e.error()).isEqualTo("rate limit");
        }

        @Test
        void theLimitIsTheConfiguredOne() {
            when(config.getRateMaxCalls()).thenReturn(2);
            post(ask());
            post(ask());

            assertThat(post(ask()).status()).isEqualTo(429);
        }

        @Test
        void zeroSwitchesTheCheckOff() {
            when(config.getRateMaxCalls()).thenReturn(0);

            assertThat(post(ask()).status()).isEqualTo(429);
        }

        @Test
        void aPathOutsideTheSitesIsRefused400() {
            assertThat(post(ask().put("path", "/home")).error()).isEqualTo("path required");
        }

        @Test
        void aLanguageThatIsAPathIsRefused400() {
            assertThat(post(ask().put("language", "en/x")).error()).isEqualTo("language required");
        }

        @Test
        void aNodeTheCallerCannotReadInDefaultIsRefused403() throws RepositoryException {
            when(repo.edit.getNode(SiteFixture.PAGE)).thenThrow(new PathNotFoundException("hidden"));

            Exchange e = post(ask());

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("cannot read node");
            assertThat(fetched).isEmpty();
        }

        @Test
        void aSiteThatSwitchedGeoOffGetsNoCheck() {
            repo.switchOff(Features.GEO);

            Exchange e = post(ask());

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("switched off for this site");
            assertThat(fetched).isEmpty();
        }

        @Test
        void aRepositoryFailureInDefaultIs500() throws RepositoryException {
            when(repo.edit.getNode(SiteFixture.PAGE)).thenThrow(new RepositoryException("secret"));

            Exchange e = post(ask());

            assertThat(e.status()).isEqualTo(500);
            assertThat(e.error()).isEqualTo("operation failed");
        }

        @Test
        void anEditorNeedsNoDashboardPermissionForThePageCheck() {
            // The drawer is for any editor who can read the page; only the stored scan needs publish.
            assertThat(post(ask()).status()).isEqualTo(200);
        }
    }

    @Nested
    class AnUnpublishedPage {

        @Test
        void isAnAnswerNotAnError() throws RepositoryException {
            when(repo.live.getNode(SiteFixture.PAGE)).thenThrow(new PathNotFoundException("not in live"));

            Exchange e = post(ask());

            assertThat(e.status()).isEqualTo(200);
            assertThat(e.json().getBoolean("published")).isFalse();
            assertThat(e.json().keySet()).containsExactly("published");
            assertThat(fetched).isEmpty();
        }

        @Test
        void aPublicUrlThatCannotBeBuiltIsRefused403() {
            urls.when(() -> PublicUrls.forNode(eq(repo.page), any(), any(), eq(base)))
                    .thenThrow(new IllegalStateException("no server name"));

            Exchange e = post(ask());

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("cannot read node");
        }
    }

    @Nested
    class TheReport {

        @Test
        void fetchesThePublishedUrlWithEachUserAgent() {
            JSONObject report = post(ask()).json();

            assertThat(report.getBoolean("published")).isTrue();
            assertThat(report.getString("url")).isEqualTo(url);
            // The JDK retries a GET whose connection dropped, so a request may arrive twice.
            assertThat(fetched).containsOnly("Mozilla/5.0 /home?ref=1", "GPTBot/1.2 /home?ref=1",
                    "ClaudeBot/1.0 /home?ref=1", "PerplexityBot/1.0 /home?ref=1");
        }

        @Test
        void listsTheAgentsInTheOrderTheyWereAskedWhateverOrderTheyAnswered() {
            JSONArray agents = post(ask()).json().getJSONArray("agents");

            assertThat(agents.length()).isEqualTo(4);
            assertThat(agents.getJSONObject(0).getString("name")).isEqualTo("Browser (control)");
            assertThat(agents.getJSONObject(1).getString("name")).isEqualTo("GPTBot");
            assertThat(agents.getJSONObject(2).getString("name")).isEqualTo("ClaudeBot");
            assertThat(agents.getJSONObject(3).getString("name")).isEqualTo("PerplexityBot");
        }

        @Test
        void readsRobotsTxtAtTheRootAndEvaluatesItOnThePathWithItsQuery() {
            // A rule like "Disallow: /*?ref=" targets the query; dropping it under-reports disallows.
            post(ask());

            siteFiles.verify(() -> SiteFilesChecker.check(base, "/home?ref=1", 4000, 800_000));
        }

        @Test
        void keepsAnExcerptOfRobotsTxtOnly() {
            JSONObject robots = post(ask()).json().getJSONObject("siteFiles").getJSONObject("robots");

            assertThat(robots.getString("rawBody")).hasSize(4000).startsWith("User-agent: GPTBot");
        }

        @Test
        void tellsTheTwoWaysPolicyAndRealityDisagree() {
            JSONObject report = post(ask()).json();

            // robots.txt disallows GPTBot, and it read the page: a content problem.
            JSONObject gpt = agent(report, "GPTBot");
            assertThat(gpt.getBoolean("robotsAllowed")).isFalse();
            assertThat(gpt.getBoolean("robotsNamed")).isTrue();
            assertThat(gpt.getString("robotsRule")).isNotEmpty();
            assertThat(gpt.getString("mismatch")).isEqualTo("reachableButDisallowed");
            // robots.txt allows ClaudeBot, and something on the way refused it: an infrastructure problem.
            JSONObject claude = agent(report, "ClaudeBot");
            assertThat(claude.getBoolean("robotsAllowed")).isTrue();
            assertThat(claude.getBoolean("robotsNamed")).isFalse();
            assertThat(claude.getString("mismatch")).isEqualTo("blockedButAllowed");
            // A fetch that never completed contradicts nothing.
            JSONObject perplexity = agent(report, "PerplexityBot");
            assertThat(perplexity.getBoolean("robotsAllowed")).isTrue();
            assertThat(perplexity.has("mismatch")).isFalse();
            // The control carries no robots token, so it has no policy to contradict.
            assertThat(agent(report, "Browser (control)").has("robotsAllowed")).isFalse();
            assertThat(report.getInt("reachableButDisallowedCount")).isEqualTo(1);
            assertThat(report.getInt("blockedButAllowedCount")).isEqualTo(1);
        }

        @Test
        void countsANetworkFailureApartFromABlock() {
            JSONObject report = post(ask()).json();

            assertThat(report.getInt("blockedCount")).isEqualTo(1);
            assertThat(report.getInt("unreachableCount")).isEqualTo(1);
            JSONObject perplexity = agent(report, "PerplexityBot");
            assertThat(perplexity.isNull("status")).isTrue();
            assertThat(report.getString("unreachableError")).isNotEmpty().isEqualTo(perplexity.getString("error"));
        }

        @Test
        void takesTheWordsOfTheControlFromTheFirstAgentThatGotThePage() {
            JSONObject report = post(ask()).json();

            int words = agent(report, "Browser (control)").getJSONObject("html").getInt("words");
            assertThat(words).isGreaterThan(agent(report, "GPTBot").getJSONObject("html").getInt("words"));
            assertThat(report.getInt("controlWords")).isEqualTo(words);
        }

        @Test
        void checksThePageRulesOnTheHtmlOfTheFirstAgentThatGotThePage() {
            ArgumentCaptor<Document> html = ArgumentCaptor.forClass(Document.class);
            when(pages.findings(eq(rules), eq(SiteFixture.PAGE), eq("en"), html.capture(), eq(GeoScore.PAGE_RULES)))
                    .thenReturn(List.of(new Finding("seo.title", "minor", "a", null),
                            new Finding("seo.title", "minor", "b", null),
                            new Finding("seo.canonical", "minor", "c", null)));

            JSONObject report = post(ask()).json();

            assertThat(html.getValue().title()).isEqualTo("Home");
            assertThat(report.getJSONArray(GeoScore.PAGE_FINDINGS).toList()).containsExactly("seo.title", "seo.canonical");
        }

        @Test
        void withNoAgentThatGotThePageThereAreNoPageFindingsAndNoControlWords() {
            siteDown = true;

            JSONObject report = post(ask()).json();

            assertThat(report.has(GeoScore.PAGE_FINDINGS)).isFalse();
            assertThat(report.getInt("controlWords")).isZero();
            assertThat(report.getInt("blockedCount")).isEqualTo(3);
        }

        @Test
        void addsTheVisibilityToGuestAndTheScore() {
            JSONObject report = post(ask()).json();

            assertThat(report.getJSONObject("visibility").getBoolean("visible")).isTrue();
            assertThat(report.getJSONObject("score").getInt("percent")).isEqualTo(70);
        }

        @Test
        void aFailedVisibilityCheckCostsOnlyItsOwnField() {
            visibility.when(() -> GuestVisibility.forPage(any(), any())).thenThrow(new RepositoryException("down"));

            Exchange e = post(ask());

            assertThat(e.status()).isEqualTo(200);
            assertThat(e.json().has("visibility")).isFalse();
            assertThat(e.json().has("score")).isTrue();
        }

        @Test
        void theStructuredDataUsesTheTitleThatTheFirstAgentRead() {
            JSONObject report = post(ask()).json();

            assertThat(report.getJSONObject("schema").getString("jsonLd")).isEqualTo("{}");
            structuredData.verify(() -> StructuredData.forNode(repo.live, SiteFixture.PAGE, base, null, "Home"));
        }
    }

    /** What the stored scan of the site says, which needs the dashboard's permission (the gate of the dashboard). */
    @Nested
    class TheStoredScan {

        private final JSONObject overrides = new JSONObject().put("jnt:page", "WebPage");

        @BeforeEach
        void aScanRan() {
            store.when(() -> ScanStore.read(SiteFixture.SITE, "en")).thenReturn(new JSONObject()
                    .put("schemaMap", overrides)
                    .put("sitemapCheckedAt", "2026-12-01")
                    .put("sitemap", new JSONObject().put("present", true))
                    .put("run", new JSONObject().put("finishedAt", "2026-12-01T03:00:00Z")
                            .put("aggregate", new JSONObject().put("percent", 81)
                                    .put("sections", new JSONArray()
                                            .put(new JSONObject().put("section", "home").put("percent", 64))))));
            languages.when(() -> Languages.forNode(SiteFixture.SITE, SiteFixture.PAGE))
                    .thenReturn(new JSONObject().put("missing", new JSONArray().put("fr")));
        }

        @Test
        void isLeftOutForAnEditorWithoutPublish() {
            // A read of one page once returned the scores of the whole site to anyone who could open it.
            JSONObject report = post(ask()).json();

            assertThat(report.keySet()).doesNotContain("templateRollup", "sitemap", "links", "vanity", "languages",
                    "context");
            store.verifyNoInteractions();
            structuredData.verify(() -> StructuredData.forNode(any(), any(), any(), eq(null), any()));
        }

        @Test
        void goesThroughTheGeoSwitchAsTheDashboardDoes() {
            // The page check reads the switch first, then the gate of the dashboard reads it again: switched
            // off in between, the stored scan is left out.
            repo.grant("publish");
            repo.features.when(() -> org.jahia.community.contentgovernance.settings.SiteFeatures
                    .isEnabled(SiteFixture.SITE, Features.GEO)).thenReturn(true, false);

            JSONObject report = post(ask()).json();

            assertThat(report.has("context")).isFalse();
            store.verifyNoInteractions();
        }

        @Test
        void isAddedForAPublisher() {
            repo.grant("publish");

            JSONObject report = post(ask()).json();

            JSONObject sitemap = report.getJSONObject("sitemap");
            assertThat(sitemap.getString("checkedAt")).isEqualTo("2026-12-01");
            assertThat(sitemap.getBoolean("present")).isTrue();
            assertThat(report.getJSONObject("languages").getJSONArray("missing").toList()).containsExactly("fr");
            JSONObject context = report.getJSONObject("context");
            assertThat(context.getInt("sitePercent")).isEqualTo(81);
            assertThat(context.getString("section")).isEqualTo("home");
            assertThat(context.getInt("sectionPercent")).isEqualTo(64);
            assertThat(context.getString("scannedAt")).isEqualTo("2026-12-01T03:00:00Z");
            structuredData.verify(() -> StructuredData.forNode(repo.live, SiteFixture.PAGE, base, overrides, "Home"));
        }

        @Test
        void aFieldTheScanSaysNothingAboutIsLeftOutRatherThanNull() {
            // The drawer reads an absent key, not a null one.
            repo.grant("publish");

            JSONObject report = post(ask()).json();

            assertThat(report.has("links")).isFalse();
            assertThat(report.has("vanity")).isFalse();
        }

        @Test
        void oneUnavailableFieldDoesNotCostTheOthers() {
            repo.grant("publish");
            languages.when(() -> Languages.forNode(any(), any())).thenThrow(new RepositoryException("down"));

            JSONObject report = post(ask()).json();

            assertThat(report.has("languages")).isFalse();
            assertThat(report.has("sitemap")).isTrue();
            assertThat(report.has("context")).isTrue();
        }

        @Test
        void neverReadsTheStoredScanWhenTheGateCannotAnswer() throws RepositoryException {
            repo.grant("publish");
            // The page check reads the node once; the gate of the stored scan reads it again and fails.
            when(repo.edit.getNode(SiteFixture.PAGE)).thenReturn(repo.page).thenThrow(new RepositoryException("down"));

            Exchange e = post(ask());

            assertThat(e.status()).isEqualTo(200);
            assertThat(e.json().has("sitemap")).isFalse();
            store.verify(() -> ScanStore.read(any(), any()), never());
        }
    }
}
