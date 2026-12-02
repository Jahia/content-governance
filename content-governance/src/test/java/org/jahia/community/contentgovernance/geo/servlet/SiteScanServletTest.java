package org.jahia.community.contentgovernance.geo.servlet;

import org.jahia.community.contentgovernance.geo.check.Freshness;
import org.jahia.community.contentgovernance.geo.check.GuestVisibility;
import org.jahia.community.contentgovernance.geo.check.Languages;
import org.jahia.community.contentgovernance.geo.check.ScanInProgressException;
import org.jahia.community.contentgovernance.geo.check.ScanStore;
import org.jahia.community.contentgovernance.geo.check.SchemaMap;
import org.jahia.community.contentgovernance.geo.check.SiteScorer;
import org.jahia.community.contentgovernance.geo.check.SitemapCheck;
import org.jahia.community.contentgovernance.geo.check.StructuredData;
import org.jahia.community.contentgovernance.geo.config.GeoReadinessConfigService;
import org.jahia.community.contentgovernance.geo.scheduler.ScanScheduler;
import org.jahia.community.contentgovernance.geo.scheduler.SiteScanJob;
import org.jahia.community.contentgovernance.geo.util.PublicUrls;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.settings.Features;
import org.jahia.community.contentgovernance.site.SiteRules;
import org.jahia.services.content.JCRNodeWrapper;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.quartz.JobDataMap;

import javax.jcr.AccessDeniedException;
import javax.jcr.RepositoryException;
import java.time.Instant;
import java.util.Date;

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
 * The site scans of the GEO dashboard: who may ask, which action does what, and which are metered.
 *
 * <p>The checks themselves are mocked; what is pinned here is the gate in front of them and what the servlet
 * hands them and answers.</p>
 */
class SiteScanServletTest {

    private static final String BASE = "https://www.acme.example";

    private final GeoReadinessConfigService config = mock(GeoReadinessConfigService.class);
    private final HtmlCheck pages = mock(HtmlCheck.class);
    private final SiteRules siteRules = mock(SiteRules.class);
    private final SiteScanServlet servlet = new SiteScanServlet(config, pages, siteRules);

    private SiteFixture repo;
    private MockedStatic<ScanStore> store;
    private MockedStatic<GuestVisibility> visibility;
    private MockedStatic<Languages> languages;
    private MockedStatic<SitemapCheck> sitemaps;
    private MockedStatic<Freshness> freshness;
    private MockedStatic<StructuredData> structuredData;
    private MockedStatic<SchemaMap> schemaMap;
    private MockedStatic<ScanScheduler> scheduler;
    private MockedStatic<SiteScorer> scorer;

    @BeforeEach
    void setUp() throws RepositoryException {
        repo = new SiteFixture().grant("publish");
        store = mockStatic(ScanStore.class);
        visibility = mockStatic(GuestVisibility.class);
        languages = mockStatic(Languages.class);
        sitemaps = mockStatic(SitemapCheck.class);
        freshness = mockStatic(Freshness.class);
        structuredData = mockStatic(StructuredData.class);
        schemaMap = mockStatic(SchemaMap.class);
        scheduler = mockStatic(ScanScheduler.class);
        scorer = mockStatic(SiteScorer.class);
        scheduler.when(() -> ScanScheduler.isValidCron(any())).thenCallRealMethod();
        // Every check answers something, as it does on a real site.
        visibility.when(() -> GuestVisibility.scanSite(any(), any(), anyInt())).thenReturn(new JSONObject());
        languages.when(() -> Languages.check(any())).thenReturn(new JSONObject());
        structuredData.when(() -> StructuredData.coverage(any(), any(), any(), any())).thenReturn(new JSONObject());
        store.when(() -> ScanStore.read(SiteFixture.SITE, "en")).thenReturn(new JSONObject().put("stored", true));
        when(config.getPublicBaseUrl()).thenReturn(" " + BASE + " ");
        when(config.getFetchTimeoutMs()).thenReturn(5000);
        when(config.getMaxBodyBytes()).thenReturn(900_000);
    }

    @AfterEach
    void tearDown() {
        for (AutoCloseable c : new AutoCloseable[] {scorer, scheduler, schemaMap, structuredData, freshness, sitemaps,
                languages, visibility, store}) {
            try {
                c.close();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
        repo.close();
    }

    private static JSONObject ask(String action) {
        return new JSONObject().put("action", action).put("path", SiteFixture.SITE).put("language", "en");
    }

    private Exchange post(JSONObject body) {
        Exchange e = Exchange.post(body);
        servlet.doPost(e.req, e.resp);
        return e;
    }

    @Nested
    class TheGate {

        @Test
        void theGuestIsRefused401() {
            repo.asGuest();

            Exchange e = post(ask("languages"));

            assertThat(e.status()).isEqualTo(401);
            languages.verifyNoInteractions();
        }

        @Test
        void aCrossSiteCallIsRefused403() {
            Exchange e = Exchange.post(ask("runScan")).header("Sec-Fetch-Site", "cross-site");

            servlet.doPost(e.req, e.resp);

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("cross-site request refused");
            scorer.verifyNoInteractions();
        }

        @Test
        void aFormPostIsRefused400() {
            Exchange e = Exchange.post("text/plain", ask("runScan").toString());

            servlet.doPost(e.req, e.resp);

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("json required");
        }

        @Test
        void aPathOutsideTheSitesIsRefused400() {
            Exchange e = post(ask("languages").put("path", "/users/jane"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("path required");
        }

        @Test
        void aLanguageThatIsAPathIsRefused400() {
            Exchange e = post(ask("languages").put("language", "en/../../x"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("language required");
        }

        @Test
        void aSiteThatSwitchedGeoOffIsRefused403() {
            repo.switchOff(Features.GEO);

            Exchange e = post(ask("languages"));

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("cannot read node");
            languages.verifyNoInteractions();
        }

        @Test
        void anEditorWithoutPublishIsRefused403() {
            when(repo.site.hasPermission("publish")).thenReturn(false);

            Exchange e = post(ask("scanStatus"));

            assertThat(e.status()).isEqualTo(403);
            store.verifyNoInteractions();
        }

        @Test
        void aScopeOutsideTheSiteIsRefused403() throws RepositoryException {
            // As a string it starts with the site; as a path it names another one.
            JCRNodeWrapper other = mock(JCRNodeWrapper.class);
            when(other.getPath()).thenReturn("/sites/other");
            when(repo.edit.getNode("/sites/acme/../other")).thenReturn(other);

            Exchange e = post(ask("runScan").put("scope", "/sites/acme/../other"));

            assertThat(e.status()).isEqualTo(403);
            scorer.verifyNoInteractions();
        }

        @Test
        void anUnknownActionIsRefused400AfterTheGate() {
            Exchange e = post(ask("dropSite"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("unknown action");
        }

        @Test
        void aRepositoryFailureIs500WithoutItsMessage() throws RepositoryException {
            when(repo.edit.getNode(SiteFixture.SITE)).thenThrow(new RepositoryException("secret detail"));

            Exchange e = post(ask("languages"));

            assertThat(e.status()).isEqualTo(500);
            assertThat(e.error()).isEqualTo("operation failed");
        }
    }

    @Nested
    class TheRateLimit {

        @ParameterizedTest
        @ValueSource(strings = {"guestVisibility", "runScan", "sitemap", "freshness"})
        void aScanIsMeteredAtThirtyInTenMinutes(String action) {
            for (int i = 0; i < 30; i++) {
                assertThat(post(ask(action)).status()).isEqualTo(200);
            }

            Exchange e = post(ask(action));

            assertThat(e.status()).isEqualTo(429);
            assertThat(e.error()).isEqualTo("rate limit");
        }

        @Test
        void theScansShareOneBudget() {
            for (int i = 0; i < 30; i++) {
                post(ask(i % 2 == 0 ? "runScan" : "freshness"));
            }

            assertThat(post(ask("guestVisibility")).status()).isEqualTo(429);
        }

        @ParameterizedTest
        @ValueSource(strings = {"scanStatus", "languages", "schema"})
        void readingWhatIsStoredIsNeverMetered(String action) {
            // The dashboard polls the status while a scan runs; a limit would make a long scan look failed.
            for (int i = 0; i < 30; i++) {
                post(ask("runScan"));
            }

            assertThat(post(ask(action)).status()).isEqualTo(200);
        }
    }

    @Nested
    class TheActions {

        @Test
        void guestVisibilityScansTheSiteUpToTheMaximumOfPages() {
            visibility.when(() -> GuestVisibility.scanSite(SiteFixture.SITE, "en", SiteScanJob.DEFAULT_MAX_PAGES))
                    .thenReturn(new JSONObject().put("hidden", 3));

            Exchange e = post(ask("guestVisibility").put("path", SiteFixture.PAGE));

            assertThat(e.status()).isEqualTo(200);
            assertThat(e.json().getInt("hidden")).isEqualTo(3);
        }

        @Test
        void languagesReadsTheCoverageOfTheSiteOfThePath() {
            languages.when(() -> Languages.check(SiteFixture.SITE)).thenReturn(new JSONObject().put("missing", 2));

            Exchange e = post(ask("languages").put("path", SiteFixture.PAGE));

            assertThat(e.json().getInt("missing")).isEqualTo(2);
        }

        @Test
        void sitemapChecksAtTheConfiguredBaseStoresAndAnswersTheStoredState() {
            JSONObject found = new JSONObject().put("present", true);
            sitemaps.when(() -> SitemapCheck.check(SiteFixture.SITE, "en", BASE, 5000, 900_000)).thenReturn(found);

            Exchange e = post(ask("sitemap"));

            assertThat(e.status()).isEqualTo(200);
            assertThat(e.json().getBoolean("stored")).isTrue();
            store.verify(() -> ScanStore.saveSitemap(SiteFixture.SITE, "en", found));
        }

        @Test
        void withNoConfiguredBaseTheBaseIsTheOneTheLiveSiteAnswersOn() {
            when(config.getPublicBaseUrl()).thenReturn("  ");
            try (MockedStatic<PublicUrls> urls = mockStatic(PublicUrls.class)) {
                Exchange e = Exchange.post(ask("sitemap"));
                urls.when(() -> PublicUrls.base(repo.site, e.req, "")).thenReturn("http://acme.local:8080");

                servlet.doPost(e.req, e.resp);

                sitemaps.verify(() -> SitemapCheck.check(SiteFixture.SITE, "en", "http://acme.local:8080", 5000, 900_000));
            }
        }

        @Test
        void freshnessUsesTheDaysOfTheRequestFirst() {
            post(ask("freshness").put("staleDays", 90));

            freshness.verify(() -> Freshness.check(SiteFixture.SITE, "en", BASE, 90));
            store.verify(() -> ScanStore.saveFreshness(eq(SiteFixture.SITE), eq("en"), any(), eq(90)));
        }

        @Test
        void freshnessThenUsesTheDaysTheSiteLastUsed() {
            store.when(() -> ScanStore.read(SiteFixture.SITE, "en")).thenReturn(new JSONObject().put("staleDays", 180));

            post(ask("freshness").put("staleDays", 0));

            freshness.verify(() -> Freshness.check(SiteFixture.SITE, "en", BASE, 180));
        }

        @Test
        void freshnessFallsBackToItsDefault() {
            post(ask("freshness"));

            freshness.verify(() -> Freshness.check(SiteFixture.SITE, "en", BASE, Freshness.DEFAULT_STALE_DAYS));
        }

        @Test
        void schemaAnswersTheCoverageWithTheVocabularyAndTheStoredMapping() {
            JSONObject mapping = new JSONObject().put("jnt:news", "NewsArticle");
            store.when(() -> ScanStore.read(SiteFixture.SITE, "en")).thenReturn(new JSONObject().put("schemaMap", mapping));
            structuredData.when(() -> StructuredData.coverage(eq(SiteFixture.SITE), eq("en"), eq(BASE), any()))
                    .thenReturn(new JSONObject().put("covered", 4));
            schemaMap.when(SchemaMap::vocabulary).thenReturn(new JSONObject().put("types", "all"));

            JSONObject answer = post(ask("schema")).json();

            assertThat(answer.getInt("covered")).isEqualTo(4);
            assertThat(answer.getJSONObject("vocabulary").getString("types")).isEqualTo("all");
            assertThat(answer.getJSONObject("schemaMap").getString("jnt:news")).isEqualTo("NewsArticle");
            structuredData.verify(() -> StructuredData.coverage(eq(SiteFixture.SITE), eq("en"), eq(BASE),
                    org.mockito.ArgumentMatchers.argThat(m -> m != null && "NewsArticle".equals(m.optString("jnt:news")))));
        }

        @Test
        void saveSchemaMapStoresTheMappingAndAnswersTheStoredState() {
            JSONObject mapping = new JSONObject().put("jnt:event", "Event");

            Exchange e = post(ask("saveSchemaMap").put("map", mapping));

            assertThat(e.json().getBoolean("stored")).isTrue();
            store.verify(() -> ScanStore.saveSchemaMap(eq(SiteFixture.SITE),
                    org.mockito.ArgumentMatchers.argThat(m -> "Event".equals(m.optString("jnt:event")))));
        }

        @Test
        void saveSchemaMapWithoutAMapStoresAnEmptyOne() {
            post(ask("saveSchemaMap"));

            store.verify(() -> ScanStore.saveSchemaMap(eq(SiteFixture.SITE),
                    org.mockito.ArgumentMatchers.argThat(m -> m.isEmpty())));
        }

        @Test
        void scanStatusAddsTheNextRunOfTheSchedule() {
            scheduler.when(() -> ScanScheduler.nextRun(SiteFixture.SITE, "en"))
                    .thenReturn(Date.from(Instant.parse("2026-12-03T03:00:00Z")));

            JSONObject answer = post(ask("scanStatus")).json();

            assertThat(answer.getBoolean("stored")).isTrue();
            assertThat(answer.getString("nextRun")).isEqualTo("2026-12-03T03:00:00Z");
        }

        @Test
        void scanStatusSaysNullWhenNothingIsScheduled() {
            JSONObject answer = post(ask("scanStatus")).json();

            assertThat(answer.isNull("nextRun")).isTrue();
        }
    }

    @Nested
    class TheSchedule {

        @Test
        void anEnabledScheduleIsStoredThenInstalledWithItsOwner() {
            Exchange e = post(ask("saveSchedule").put("cron", " 0 0 3 * * ? ").put("enabled", true));

            assertThat(e.status()).isEqualTo(200);
            // The owner is recorded so that each run asks again whether this account is still entitled to it.
            store.verify(() -> ScanStore.saveConfig(SiteFixture.SITE, "0 0 3 * * ?", true, SiteFixture.SITE, BASE,
                    "/users/jane"));
            ArgumentCaptor<JobDataMap> data = ArgumentCaptor.forClass(JobDataMap.class);
            scheduler.verify(() -> ScanScheduler.schedule(eq(SiteFixture.SITE), eq("en"), eq("0 0 3 * * ?"),
                    data.capture()));
            JobDataMap job = data.getValue();
            assertThat(job.getString(SiteScanJob.SITE_PATH)).isEqualTo(SiteFixture.SITE);
            assertThat(job.getString(SiteScanJob.LANGUAGE)).isEqualTo("en");
            assertThat(job.getString(SiteScanJob.SCOPE)).isEqualTo(SiteFixture.SITE);
            assertThat(job.getString(SiteScanJob.BASE_URL)).isEqualTo(BASE);
            assertThat(job.getInt(SiteScanJob.TIMEOUT_MS)).isEqualTo(5000);
            assertThat(job.getInt(SiteScanJob.MAX_BYTES)).isEqualTo(900_000);
            assertThat(job.getInt(SiteScanJob.MAX_PAGES)).isEqualTo(SiteScanJob.DEFAULT_MAX_PAGES);
            assertThat(job.getString(SiteScanJob.USER_KEY)).isEqualTo("/users/jane");
        }

        @Test
        void theScopeIsStoredAsTheRepositoryResolvedIt() throws RepositoryException {
            JCRNodeWrapper news = mock(JCRNodeWrapper.class);
            when(news.getPath()).thenReturn("/sites/acme/home/news");
            when(repo.edit.getNode("/sites/acme/home/./news")).thenReturn(news);

            post(ask("saveSchedule").put("cron", "0 0 3 * * ?").put("enabled", true)
                    .put("scope", " /sites/acme/home/./news "));

            store.verify(() -> ScanStore.saveConfig(SiteFixture.SITE, "0 0 3 * * ?", true, "/sites/acme/home/news",
                    BASE, "/users/jane"));
        }

        @Test
        void aDisabledScheduleIsStoredAndItsTriggerRemoved() {
            post(ask("saveSchedule").put("cron", "").put("enabled", false));

            store.verify(() -> ScanStore.saveConfig(SiteFixture.SITE, "", false, SiteFixture.SITE, BASE, "/users/jane"));
            scheduler.verify(() -> ScanScheduler.unschedule(SiteFixture.SITE, "en"));
            scheduler.verify(() -> ScanScheduler.schedule(any(), any(), any(), any()), never());
        }

        @Test
        void anInvalidCronStoresAndSchedulesNothing() {
            Exchange e = post(ask("saveSchedule").put("cron", "every night").put("enabled", true));

            assertThat(e.json().getString("error")).isEqualTo("invalid cron");
            store.verify(() -> ScanStore.saveConfig(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any(),
                    any(), any()), never());
            scheduler.verify(() -> ScanScheduler.schedule(any(), any(), any(), any()), never());
        }

        @Test
        void theAnswerIsTheStatusWithTheNextRun() {
            scheduler.when(() -> ScanScheduler.nextRun(SiteFixture.SITE, "en"))
                    .thenReturn(Date.from(Instant.parse("2026-12-03T03:00:00Z")));

            JSONObject answer = post(ask("saveSchedule").put("cron", "0 0 3 * * ?").put("enabled", true)).json();

            assertThat(answer.getString("nextRun")).isEqualTo("2026-12-03T03:00:00Z");
        }
    }

    @Nested
    class TheRunNow {

        @Test
        void scansWithTheConfigurationAndTheBaseThenAnswersTheStoredState() {
            ArgumentCaptor<SiteScorer.Options> options = ArgumentCaptor.forClass(SiteScorer.Options.class);

            Exchange e = post(ask("runScan"));

            assertThat(e.status()).isEqualTo(200);
            assertThat(e.json().getBoolean("stored")).isTrue();
            scorer.verify(() -> SiteScorer.scan(eq(SiteFixture.SITE), eq("en"), options.capture()));
            SiteScorer.Options opts = options.getValue();
            assertThat(opts.fetchTimeoutMs).isEqualTo(5000);
            assertThat(opts.maxBodyBytes).isEqualTo(900_000);
            assertThat(opts.publicBaseUrl).isEqualTo(BASE);
            assertThat(opts.maxPages).isEqualTo(SiteScanJob.DEFAULT_MAX_PAGES);
            assertThat(opts.scope).isEqualTo(SiteFixture.SITE);
        }

        @Test
        void aScanAlreadyRunningIs409AndIsNotMarkedFailed() {
            // The run that holds the site is still going: marking it failed would destroy its state.
            scorer.when(() -> SiteScorer.scan(anyString(), anyString(), any()))
                    .thenThrow(new ScanInProgressException(SiteFixture.SITE, "en"));

            Exchange e = post(ask("runScan"));

            assertThat(e.status()).isEqualTo(409);
            assertThat(e.error()).isEqualTo("a scan is already running");
            store.verify(() -> ScanStore.failRun(any(), any(), any()), never());
        }

        @Test
        void aFailedScanIsRecordedAsFailedAndAnswered500() {
            // The run record is how the dashboard learns it failed; without it the UI says running for ever.
            scorer.when(() -> SiteScorer.scan(anyString(), anyString(), any()))
                    .thenThrow(new RepositoryException("disk full"));

            Exchange e = post(ask("runScan"));

            assertThat(e.status()).isEqualTo(500);
            assertThat(e.error()).isEqualTo("operation failed");
            store.verify(() -> ScanStore.failRun(SiteFixture.SITE, "en", "scan failed"));
        }

        @Test
        void anAccessDeniedFromTheGateIs403() throws RepositoryException {
            when(repo.edit.getNode(SiteFixture.SITE)).thenThrow(new AccessDeniedException("no"));

            Exchange e = post(ask("runScan"));

            assertThat(e.status()).isEqualTo(403);
            scorer.verify(() -> SiteScorer.scan(any(), any(), any()), never());
            visibility.verify(() -> GuestVisibility.scanSite(any(), any(), anyInt()), never());
        }
    }
}
