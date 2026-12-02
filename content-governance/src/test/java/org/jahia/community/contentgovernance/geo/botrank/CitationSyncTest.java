package org.jahia.community.contentgovernance.geo.botrank;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** Grouping, resolution and the variation guard on data only, and a whole sync of one site ({@link Run}). */
class CitationSyncTest {

    private static final List<String> HOSTS = Arrays.asList("example.com");

    private static BotRankClient.CitedPage page(String url, int rank, int citations, Integer variation) {
        return new BotRankClient.CitedPage(url, rank, citations, variation);
    }

    private static PageResolver resolver(JSONObject mappings) {
        Map<String, PageResolver.Target> byPath = new HashMap<>();
        byPath.put("/fr/home.html", new PageResolver.Target("/sites/demo/home", "fr", "published"));
        byPath.put("/assurance-habitation", new PageResolver.Target("/sites/demo/home/habitation", "fr", "vanity"));
        Map<String, String> langs = new HashMap<>();
        langs.put("/sites/demo/home/old", "fr");
        return PageResolver.of("/sites/demo", byPath, langs, mappings);
    }

    @Test
    void severalUrlsOfOnePageAddUp() {
        PageResolver r = resolver(new JSONObject());
        Map<String, CitationSync.Group> groups = CitationSync.group(Arrays.asList(
                page("https://example.com/fr/home.html", 3, 5, 2),
                page("https://www.example.com/fr/home.html/?utm_source=x", 7, 1, 1),
                page("https://example.com/assurance-habitation", 1, 9, -1)), HOSTS, r::resolve);

        CitationSync.Group home = groups.get("/sites/demo/home@fr");
        assertThat(home.citations).isEqualTo(6);
        assertThat(home.variation).isEqualTo(3);
        assertThat(home.rank).isEqualTo(3);
        assertThat(home.byCitations().get(0).url).isEqualTo("https://example.com/fr/home.html");
        assertThat(groups.get("/sites/demo/home/habitation@fr").target.via).isEqualTo("vanity");
    }

    @Test
    void oneUnknownVariationMakesTheSumUnknown() {
        Map<String, CitationSync.Group> groups = CitationSync.group(Arrays.asList(
                page("https://example.com/fr/home.html", 1, 5, 2),
                page("https://example.com/fr/home.html#a", 2, 1, null)), HOSTS, resolver(new JSONObject())::resolve);
        assertThat(groups.get("/sites/demo/home@fr").variation).isNull();
    }

    @Test
    void urlsOnOtherHostsAreIgnoredEvenIfTheyResolve() {
        Map<String, CitationSync.Group> groups = CitationSync.group(Arrays.asList(
                page("https://fr.example.com/fr/home.html", 1, 5, 0)), HOSTS, resolver(new JSONObject())::resolve);
        assertThat(groups).isEmpty();
    }

    @Test
    void manualMappingWinsAndQueriesOnlyResolveThroughIt() {
        JSONObject mappings = new JSONObject().put(CitedUrls.key("https://example.com/legacy?id=4"), "/sites/demo/home/old@fr");
        PageResolver r = resolver(mappings);
        assertThat(r.resolve("https://example.com/legacy?id=4").via).isEqualTo("mapping");
        assertThat(r.resolve("https://example.com/legacy?id=5")).isNull();
        assertThat(r.resolve("https://example.com/sites/demo/home/old.html").jcrPath).isEqualTo("/sites/demo/home/old");
        assertThat(r.resolve("https://example.com/sites/other/x.html")).isNull();
    }

    @Test
    void unresolvedListsTheSiteOnlyMostCitedFirst() {
        JSONArray left = CitationSync.unresolved(Arrays.asList(
                page("https://example.com/nowhere", 4, 2, null),
                page("https://example.com/fr/home.html", 1, 9, null),
                page("https://example.com/elsewhere", 2, 7, null),
                page("https://other.com/x", 3, 50, null)), HOSTS, resolver(new JSONObject())::resolve);
        assertThat(left.length()).isEqualTo(2);
        assertThat(left.getJSONObject(0).getString("url")).isEqualTo("https://example.com/elsewhere");
    }

    @Test
    void variationsAreDroppedWhenThePreviousWindowHadNoRun() {
        JSONArray in = new JSONArray().put(new JSONObject().put("id", "p").put("text", "Q?").put("market", "fr")
                .put("citationCount", 14).put("citationCountVariation", 14).put("lastCitationDay", "2026-10-15"));
        assertThat(CitationSync.prompts(in, false).getJSONObject(0).isNull("variation")).isTrue();
        assertThat(CitationSync.prompts(in, true).getJSONObject(0).getInt("variation")).isEqualTo(14);
    }

    @Test
    void textFromBotRankIsBounded() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            sb.append('x');
        }
        assertThat(CitationSync.text(sb.toString())).hasSize(CitationSync.MAX_TEXT);
        assertThat(CitationSync.text(null)).isEmpty();
    }

    private static CitationSync.Group group(int variation) {
        CitationSync.Group g = new CitationSync.Group(new PageResolver.Target("/sites/demo/home", "fr", "published"));
        g.add(page("https://example.com/fr/home.html", 1, 14, variation));
        return g;
    }

    private static final LocalDate START = LocalDate.of(2026, 9, 16);
    private static final LocalDate END = LocalDate.of(2026, 10, 15);

    private static BotRankClient answering(String history) {
        return new BotRankClient("https://api.example/v1", "brk_x", (uri, key, project) -> {
            String path = uri.getPath();
            if (path.endsWith("citation-history")) {
                return new BotRankClient.Response(200, history);
            }
            if (path.endsWith("citation-total")) {
                return new BotRankClient.Response(200, "{\"citationCount\":14,\"aiSurfaces\":[]}");
            }
            return new BotRankClient.Response(200, "{}");
        });
    }

    private static CitationSync.Window window(BotRankClient client) {
        return new CitationSync.Window(client, "p", START, END, 3);
    }

    /** Like BotRank: one registrable domain per call, read from the path; a subdomain reads its domain. */
    private static BotRankClient twoDomains() {
        return new BotRankClient("https://api.example/v1", "brk_x", (uri, key, project) -> {
            String path = uri.getPath();
            String pages = "[]";
            if (path.endsWith("/sites/a.com/pages") || path.endsWith("/sites/fr.a.com/pages")) {
                pages = "[{\"url\":\"https://a.com/x\",\"rank\":1,\"citationCount\":9,\"citationCountVariation\":null},"
                        + "{\"url\":\"https://fr.a.com/y\",\"rank\":2,\"citationCount\":3,\"citationCountVariation\":1}]";
            } else if (path.endsWith("/sites/b.org/pages")) {
                pages = "[{\"url\":\"https://b.org/z\",\"rank\":1,\"citationCount\":5,\"citationCountVariation\":2}]";
            }
            return new BotRankClient.Response(200, "{\"pages\":" + pages + ",\"nextCursor\":null}");
        });
    }

    @Test
    void hostsOnSeveralDomainsAreAllReadAndRankedAcrossTheSite() throws Exception {
        List<BotRankClient.CitedPage> pages = CitationSync.citedPages(twoDomains(), "p",
                Arrays.asList("a.com", "fr.a.com", "b.org"), BotRankClient.Period.allTime());

        // Both domains are read; the a.com pages, listed for a.com and again for fr.a.com, count once.
        assertThat(pages).extracting(p -> p.url)
                .containsExactly("https://a.com/x", "https://b.org/z", "https://fr.a.com/y");
        // One ranking for the site, most cited first.
        assertThat(pages).extracting(p -> p.rank).containsExactly(1, 2, 3);
        assertThat(pages.get(1).variation).isEqualTo(2);
    }

    @Test
    void aSingleDomainKeepsBotRankOrder() throws Exception {
        List<BotRankClient.CitedPage> pages = CitationSync.citedPages(twoDomains(), "p",
                Arrays.asList("a.com"), BotRankClient.Period.allTime());
        assertThat(pages).extracting(p -> p.url).containsExactly("https://a.com/x", "https://fr.a.com/y");
        assertThat(pages).extracting(p -> p.rank).containsExactly(1, 2);
    }

    @Test
    void aVariationIsKeptWhenThePreviousWindowHadARun() throws Exception {
        JSONObject e = CitationSync.recentEntry(window(answering("{\"days\":[{\"date\":\"2026-09-01\",\"citationCount\":0},{\"date\":\"2026-10-01\",\"citationCount\":14}]}")),
                group(14), 14);
        assertThat(e.getInt("variation")).isEqualTo(14);
        assertThat(e.getInt("previousRunDays")).isEqualTo(1);
    }

    @Test
    void aVariationAgainstAnEmptyPreviousWindowIsDropped() throws Exception {
        JSONObject e = CitationSync.recentEntry(window(answering("{\"days\":[{\"date\":\"2026-10-01\",\"citationCount\":14}]}")),
                group(14), 14);
        assertThat(e.isNull("variation")).isTrue();
    }

    @Test
    void aPageWhoseDetailsFailNeverCarriesTheRawVariation() throws Exception {
        BotRankClient failing = new BotRankClient("https://api.example/v1", "brk_x",
                (uri, key, project) -> new BotRankClient.Response(503, "down"));
        CitationSync.Window w = window(failing);
        JSONObject e = CitationSync.recentEntry(w, group(14), 14);
        assertThat(e.isNull("variation")).isTrue();
        assertThat(e.getBoolean("detailsMissing")).isTrue();
        assertThat(w.failures).isEqualTo(1);
    }

    /** The whole sync of one site, against a client that answers as BotRank does and a repository in memory. */
    @Nested
    class Run {

        private static final String SITE = "/sites/demo";
        /** 06:00 in Paris, before the hour the sync stops waiting for BotRank. */
        private final Clock early = Clock.fixed(Instant.parse("2026-12-01T05:00:00Z"), ZoneOffset.UTC);
        private final BotRankClient client = mock(BotRankClient.class);
        private final BotRankConnections connections = mock(BotRankConnections.class);
        private final List<BotRankClient.CitedPage> recent = new ArrayList<>();
        private final List<BotRankClient.CitedPage> ever = new ArrayList<>();
        private FakeRepository repo;
        private MockedStatic<PageResolver> resolvers;
        private MockedStatic<SiteCitations> site;

        @BeforeEach
        void setUp() throws Exception {
            repo = new FakeRepository();
            repo.site("demo", "fr");
            CitationStore.saveSettings(SITE, "acme", "2188", Arrays.asList("Example.com", "example.com"), true,
                    "06:30", "/users/jane");
            BotRankConnection connection = mock(BotRankConnection.class);
            when(connection.client()).thenReturn(client);
            when(connections.forSite("acme", "demo")).thenReturn(connection);
            when(client.freshness("2188")).thenReturn(new BotRankClient.Freshness("2026-12-01T04:00:00Z", false));
            when(client.citedPages(eq("2188"), any(), any(), any())).thenAnswer(inv ->
                    inv.<BotRankClient.Period>getArgument(3).start == null ? ever : recent);
            when(client.pageRead(any(), any(), any(), any(), anyInt())).thenAnswer(inv -> {
                if ("citation-history".equals(inv.getArgument(1))) {
                    return new JSONObject("{\"days\":[{\"date\":\"2026-10-20\",\"citationCount\":1},"
                            + "{\"date\":\"2026-11-20\",\"citationCount\":4},{\"date\":\"soon\"}]}");
                }
                if ("citation-total".equals(inv.getArgument(1))) {
                    return new JSONObject("{\"aiSurfaces\":[{\"aiSurface\":\"chatgpt\",\"citationCount\":3},"
                            + "{\"aiSurface\":\"perplexity\",\"citationCount\":5}]}");
                }
                return new JSONObject();
            });
            PageResolver resolver = resolver(new JSONObject());
            resolvers = mockStatic(PageResolver.class, CALLS_REAL_METHODS);
            resolvers.when(() -> PageResolver.build(any(), any(), any())).thenReturn(resolver);
            site = mockStatic(SiteCitations.class);
            site.when(() -> SiteCitations.read(any(), any(), any(), any())).thenReturn(new JSONObject().put("visibility", 12));
        }

        @AfterEach
        void tearDown() {
            site.close();
            resolvers.close();
            repo.close();
        }

        @Test
        void theCitedPagesOfTheSiteAreStoredWithTheirDetailsAndThoseCitedBeforeTheWindowToo() throws Exception {
            recent.add(page("https://example.com/fr/home.html", 1, 6, 2));
            ever.add(page("https://example.com/fr/home.html", 1, 30, null));
            ever.add(page("https://example.com/assurance-habitation", 2, 9, null));
            ever.add(page("https://example.com/nowhere", 3, 4, null));

            CitationSync.Result result = CitationSync.run(SITE, connections, "https://example.com", 0, early);

            assertThat(result.outcome).isEqualTo(CitationSync.Outcome.DONE);
            assertThat(result.message).isEmpty();
            JSONObject status = CitationStore.status(SITE);
            assertThat(status.getString("status")).isEqualTo(CitationStore.STATUS_DONE);
            assertThat(status.getString("latestAnswerAt")).isEqualTo("2026-12-01T04:00:00Z");
            assertThat(status.getInt("citedPages")).isEqualTo(2);
            assertThat(status.getJSONArray("unresolved").getJSONObject(0).getString("url"))
                    .isEqualTo("https://example.com/nowhere");
            assertThat(CitationStore.site(SITE).getInt("visibility")).isEqualTo(12);

            JSONObject home = CitationStore.page(SITE, "/sites/demo/home", "fr");
            assertThat(home.getBoolean("recent")).isTrue();
            assertThat(home.getInt("citations")).isEqualTo(6);
            assertThat(home.getInt("everCitations")).isEqualTo(30);
            assertThat(home.getInt("rankOf")).isEqualTo(1);
            assertThat(home.getInt("rank")).isEqualTo(1);
            assertThat(home.getString("via")).isEqualTo("published");
            // Thirty days ending today in Paris; a day before the window counts as a previous run.
            assertThat(home.getJSONObject("period").getString("start")).isEqualTo("2026-11-02");
            assertThat(home.getJSONObject("period").getString("end")).isEqualTo("2026-12-01");
            assertThat(home.getInt("previousRunDays")).isEqualTo(1);
            assertThat(home.getInt("variation")).isEqualTo(2);
            assertThat(home.getJSONArray("history").length()).as("a day that is not a date is dropped").isEqualTo(1);
            assertThat(home.getJSONArray("aiSurfaces").getJSONObject(0).getString("aiSurface")).isEqualTo("perplexity");

            JSONObject older = CitationStore.page(SITE, "/sites/demo/home/habitation", "fr");
            assertThat(older.getBoolean("recent")).isFalse();
            assertThat(older.getInt("citations")).isZero();
            assertThat(older.getInt("everCitations")).isEqualTo(9);
            assertThat(older.isNull("variation")).isTrue();
            assertThat(older.getString("via")).isEqualTo("vanity");
        }

        @Test
        void aSiteNotBoundToBotRankIsSkipped() throws Exception {
            CitationStore.saveSettings(SITE, "acme", "", Arrays.asList("example.com"), true, "06:30", "");

            CitationSync.Result result = CitationSync.run(SITE, connections, "https://example.com", 0, early);

            assertThat(result.outcome).isEqualTo(CitationSync.Outcome.SKIPPED);
            assertThat(CitationStore.status(SITE).getString("status")).isEqualTo(CitationStore.STATUS_IDLE);
        }

        @Test
        void aSiteWhoseSettingsCannotBeReadFails() {
            CitationSync.Result result = CitationSync.run("/sites/gone", connections, "https://example.com", 0, early);

            assertThat(result.outcome).isEqualTo(CitationSync.Outcome.FAILED);
            assertThat(result.message).isEqualTo("the site settings could not be read");
        }

        @Test
        void aSyncAlreadyRunningIsSkipped() throws Exception {
            CitationStore.tryBegin(SITE);

            assertThat(CitationSync.run(SITE, connections, "https://example.com", 0, early).outcome)
                    .isEqualTo(CitationSync.Outcome.SKIPPED);
        }

        @Test
        void aConnectionTheSiteMayNotUseFailsTheSyncAndSaysWhich() throws Exception {
            when(connections.forSite("acme", "demo")).thenReturn(null);

            CitationSync.Result result = CitationSync.run(SITE, connections, "https://example.com", 0, early);

            assertThat(result.outcome).isEqualTo(CitationSync.Outcome.FAILED);
            assertThat(result.message).isEqualTo("the connection \"acme\" is not available to this site");
            assertThat(CitationStore.status(SITE).getString("message")).isEqualTo(result.message);
        }

        @Test
        void whileBotRankIsStillCollectingTheSyncWaitsUntilHalfPastTenOrItsLastAttempt() throws Exception {
            when(client.freshness("2188")).thenReturn(new BotRankClient.Freshness(null, true));

            CitationSync.Result waiting = CitationSync.run(SITE, connections, "https://example.com", 0, early);
            assertThat(waiting.outcome).isEqualTo(CitationSync.Outcome.RETRY);
            assertThat(CitationStore.status(SITE).getString("status")).isEqualTo(CitationStore.STATUS_IDLE);

            assertThat(CitationSync.run(SITE, connections, "https://example.com", CitationSync.MAX_ATTEMPTS, early).outcome)
                    .isEqualTo(CitationSync.Outcome.DONE);
            // 10:31 in Paris.
            Clock late = Clock.fixed(Instant.parse("2026-12-01T09:31:00Z"), ZoneOffset.UTC);
            assertThat(CitationSync.run(SITE, connections, "https://example.com", 1, late).outcome)
                    .isEqualTo(CitationSync.Outcome.DONE);
        }

        @Test
        void aRefusalOfBotRankFailsTheSyncWithItsMessageAndKeepsThePreviousPages() throws Exception {
            CitationStore.finish(SITE, List.of(new JSONObject().put("jcrPath", "/sites/demo/home").put("language", "fr")),
                    new JSONArray(), null, "", new JSONObject());
            when(client.freshness("2188")).thenThrow(new BotRankException("revoked-api-key", 401, "the API key was revoked"));

            CitationSync.Result result = CitationSync.run(SITE, connections, "https://example.com", 0, early);

            assertThat(result.outcome).isEqualTo(CitationSync.Outcome.FAILED);
            assertThat(result.message).isEqualTo("the API key was revoked");
            assertThat(CitationStore.page(SITE, "/sites/demo/home", "fr")).isNotNull();
        }

        @Test
        void aFailureOnTheJahiaSideNamesNoDetail() throws Exception {
            when(client.freshness("2188")).thenThrow(new IllegalStateException("secret detail"));

            CitationSync.Result result = CitationSync.run(SITE, connections, "https://example.com", 0, early);

            assertThat(result.message).isEqualTo("the sync failed on the Jahia side; see the server log");
        }

        @Test
        void pagesWhoseDetailsBotRankCannotFindKeepTheirTotalsAndTheNoteSaysSo() throws Exception {
            recent.add(page("https://example.com/fr/home.html", 1, 6, 2));
            ever.add(page("https://example.com/fr/home.html", 1, 6, 2));
            when(client.pageRead(any(), any(), any(), any(), anyInt()))
                    .thenThrow(new BotRankException("not-found", 404, "no such page"));
            site.when(() -> SiteCitations.read(any(), any(), any(), any())).thenReturn(new JSONObject().put("failures", 2));

            CitationSync.Result result = CitationSync.run(SITE, connections, "https://example.com", 0, early);

            assertThat(result.outcome).isEqualTo(CitationSync.Outcome.DONE);
            assertThat(result.message).isEqualTo("2 site-level read(s) failed: the dashboard shows what BotRank answered. "
                    + "1 page(s) kept their totals only: BotRank did not answer for their details");
            assertThat(CitationStore.page(SITE, "/sites/demo/home", "fr").getBoolean("detailsMissing")).isTrue();
        }

        @Test
        void aRefusalOfTheDetailsOfOnePageFailsTheWholeSync() throws Exception {
            recent.add(page("https://example.com/fr/home.html", 1, 6, 2));
            when(client.pageRead(any(), any(), any(), any(), anyInt()))
                    .thenThrow(new BotRankException("forbidden", 403, "the project is not yours"));

            CitationSync.Result result = CitationSync.run(SITE, connections, "https://example.com", 0, early);

            assertThat(result.outcome).isEqualTo(CitationSync.Outcome.FAILED);
            assertThat(result.message).isEqualTo("the project is not yours");
        }

        @Test
        void beyondTheTwoHundredMostCitedPagesOnlyTotalsAreKeptAndTheNoteSaysSo() throws Exception {
            Map<String, PageResolver.Target> byPath = new HashMap<>();
            for (int i = 0; i < 201; i++) {
                recent.add(page("https://example.com/p" + i, i + 1, 1000 - i, 0));
                byPath.put("/p" + i, new PageResolver.Target("/sites/demo/p" + i, "fr", "published"));
            }
            PageResolver many = PageResolver.of(SITE, byPath, new HashMap<>(), new JSONObject());
            resolvers.when(() -> PageResolver.build(any(), any(), any())).thenReturn(many);

            CitationSync.Result result = CitationSync.run(SITE, connections, "https://example.com", 0, early);

            assertThat(result.outcome).isEqualTo(CitationSync.Outcome.DONE);
            assertThat(result.message).isEqualTo("1 less cited page(s) kept their totals only: details are read for the "
                    + "200 most cited pages");
            JSONObject least = CitationStore.page(SITE, "/sites/demo/p200", "fr");
            assertThat(least.getBoolean("detailsSkipped")).isTrue();
            assertThat(least.getInt("rankOf")).isEqualTo(201);
            assertThat(CitationStore.page(SITE, "/sites/demo/p0", "fr").has("detailsSkipped")).isFalse();
        }

        @Test
        void moreThanTwentyPagesWithoutDetailsFailTheSync() throws Exception {
            Map<String, PageResolver.Target> byPath = new HashMap<>();
            for (int i = 0; i < 21; i++) {
                recent.add(page("https://example.com/p" + i, i + 1, 30 - i, 0));
                byPath.put("/p" + i, new PageResolver.Target("/sites/demo/p" + i, "fr", "published"));
            }
            PageResolver many = PageResolver.of(SITE, byPath, new HashMap<>(), new JSONObject());
            resolvers.when(() -> PageResolver.build(any(), any(), any())).thenReturn(many);
            when(client.pageRead(any(), any(), any(), any(), anyInt()))
                    .thenThrow(new BotRankException(BotRankException.UNREACHABLE, 0, "timed out"));

            CitationSync.Result result = CitationSync.run(SITE, connections, "https://example.com", 0, early);

            assertThat(result.outcome).isEqualTo(CitationSync.Outcome.FAILED);
            assertThat(result.message).isEqualTo("too many pages could not be read: timed out");
        }
    }
}
