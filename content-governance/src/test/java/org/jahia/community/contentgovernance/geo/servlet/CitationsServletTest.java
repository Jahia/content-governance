package org.jahia.community.contentgovernance.geo.servlet;

import org.jahia.community.contentgovernance.geo.botrank.BotRankClient;
import org.jahia.community.contentgovernance.geo.botrank.BotRankConnection;
import org.jahia.community.contentgovernance.geo.botrank.BotRankConnections;
import org.jahia.community.contentgovernance.geo.botrank.BotRankException;
import org.jahia.community.contentgovernance.geo.botrank.CitationFixtures;
import org.jahia.community.contentgovernance.geo.botrank.CitationScheduler;
import org.jahia.community.contentgovernance.geo.botrank.CitationStore;
import org.jahia.community.contentgovernance.settings.Features;
import org.jahia.services.content.JCRNodeWrapper;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.quartz.SchedulerException;

import javax.jcr.PathNotFoundException;
import javax.jcr.RepositoryException;
import java.time.Instant;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

/**
 * BotRank citations: the drawer's read of one page, the dashboard's read of the site, and the settings of the
 * site. Every route needs the tab {@code geo.citations} on; the reads need the page or the dashboard's
 * permission, the settings {@code site-admin}. No answer carries the API key of a connection.
 */
class CitationsServletTest {

    private static final String CITATIONS = Features.GEO + ".citations";
    private static final List<String> HOSTS = List.of("acme.example");

    private final BotRankConnections connections = mock(BotRankConnections.class);
    private final CitationsServlet servlet = new CitationsServlet(connections);
    private final BotRankConnection connection = mock(BotRankConnection.class);

    private SiteFixture repo;
    private MockedStatic<CitationStore> store;
    private MockedStatic<CitationScheduler> scheduler;

    @BeforeEach
    void setUp() throws RepositoryException {
        repo = new SiteFixture();
        store = mockStatic(CitationStore.class);
        scheduler = mockStatic(CitationScheduler.class);
        when(repo.site.getServerName()).thenReturn("www.acme.example");
        when(repo.site.getServerNameAliases()).thenReturn(List.of("acme.example"));
        notConnected();
        store.when(() -> CitationStore.status(SiteFixture.SITE)).thenReturn(new JSONObject()
                .put("status", CitationStore.STATUS_DONE).put("syncedAt", "2026-12-01T06:30:00Z")
                .put("latestAnswerAt", "2026-11-30").put("citedPages", 7)
                .put("unresolved", new JSONArray().put("https://acme.example/old").put("https://acme.example/gone")));
        when(connection.id()).thenReturn("acme-org");
        when(connection.label()).thenReturn("Acme organisation");
        when(connections.forSite("acme-org", "acme")).thenReturn(connection);
        when(connections.visibleTo("acme")).thenReturn(List.of(connection));
    }

    @AfterEach
    void tearDown() {
        scheduler.close();
        store.close();
        repo.close();
    }

    private void connected(boolean enabled) {
        store.when(() -> CitationStore.settings(SiteFixture.SITE)).thenReturn(
                CitationFixtures.settings("acme-org", "p1", HOSTS, enabled, "06:30", "/users/admin"));
    }

    private void notConnected() {
        store.when(() -> CitationStore.settings(SiteFixture.SITE)).thenReturn(
                CitationFixtures.settings("", "", Collections.emptyList(), false, "06:30", ""));
    }

    private Exchange getPage() {
        Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en");
        servlet.doGet(e.req, e.resp);
        return e;
    }

    private Exchange getSite() {
        Exchange e = Exchange.get("scope", "site", "path", SiteFixture.SITE, "language", "en");
        servlet.doGet(e.req, e.resp);
        return e;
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
    class TheReadOfAPage {

        @Test
        void theGuestIsRefused401() {
            repo.asGuest();

            assertThat(getPage().status()).isEqualTo(401);
        }

        @Test
        void aMalformedLanguageIsRefused400() {
            Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en/../x");

            servlet.doGet(e.req, e.resp);

            assertThat(e.status()).isEqualTo(400);
        }

        @Test
        void aNodeTheCallerCannotReadIsRefused403() throws RepositoryException {
            when(repo.edit.getNode(SiteFixture.PAGE)).thenThrow(new PathNotFoundException("hidden"));

            Exchange e = getPage();

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("cannot read node");
        }

        @Test
        void aSiteThatSwitchedTheCitationsOffSaysSo() {
            // Typed, so the screen says the feature is off instead of blaming the caller's rights.
            repo.switchOff(CITATIONS);

            Exchange e = getPage();

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.json().getString("type")).isEqualTo("switchedOff");
            store.verifyNoInteractions();
        }

        @Test
        void aNodeThatIsNeitherAPageNorAMainResourceIsRefused403() throws RepositoryException {
            // A site user's own profile node is readable under /sites; it must not read the sync status.
            JCRNodeWrapper profile = mock(JCRNodeWrapper.class);
            when(profile.getResolveSite()).thenReturn(repo.site);
            when(repo.edit.getNode("/sites/acme/users/jane")).thenReturn(profile);
            Exchange e = Exchange.get("path", "/sites/acme/users/jane", "language", "en");

            servlet.doGet(e.req, e.resp);

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("cannot read node");
            store.verifyNoInteractions();
        }

        @Test
        void aMainResourceIsReadLikeAPage() throws RepositoryException {
            when(repo.page.isNodeType("jnt:page")).thenReturn(false);
            when(repo.page.isNodeType("jmix:mainResource")).thenReturn(true);

            assertThat(getPage().status()).isEqualTo(200);
        }

        @Test
        void aSiteNotConnectedSaysSoAndWhetherTheCallerMayConnectIt() {
            repo.grant("site-admin");

            JSONObject answer = getPage().json();

            assertThat(answer.getBoolean("configured")).isFalse();
            assertThat(answer.getBoolean("canConfigure")).isTrue();
            assertThat(answer.has("page")).isFalse();
        }

        @Test
        void aConnectionThatIsOffReadsAsNotConfigured() {
            connected(false);

            assertThat(getPage().json().getBoolean("configured")).isFalse();
        }

        @Test
        void aConnectedSiteAnswersTheStoredFiguresOfThePage() {
            connected(true);
            store.when(() -> CitationStore.page(SiteFixture.SITE, SiteFixture.PAGE, "en"))
                    .thenReturn(new JSONObject().put("citations", 12));

            JSONObject answer = getPage().json();

            assertThat(answer.getBoolean("configured")).isTrue();
            assertThat(answer.getBoolean("canConfigure")).isFalse();
            assertThat(answer.getString("status")).isEqualTo(CitationStore.STATUS_DONE);
            assertThat(answer.getString("syncedAt")).isEqualTo("2026-12-01T06:30:00Z");
            assertThat(answer.getString("latestAnswerAt")).isEqualTo("2026-11-30");
            assertThat(answer.getInt("citedPages")).isEqualTo(7);
            assertThat(answer.getBoolean("published")).isTrue();
            assertThat(answer.getJSONObject("page").getInt("citations")).isEqualTo(12);
        }

        @Test
        void aPageNeverPublishedHasNoCitations() throws RepositoryException {
            connected(true);
            when(repo.live.getNode(SiteFixture.PAGE)).thenThrow(new PathNotFoundException("not in live"));

            JSONObject answer = getPage().json();

            assertThat(answer.getBoolean("published")).isFalse();
            assertThat(answer.isNull("page")).isTrue();
        }

        @Test
        void aStoreFailureIs500WithoutItsMessage() {
            store.when(() -> CitationStore.settings(SiteFixture.SITE)).thenThrow(new RepositoryException("secret"));

            Exchange e = getPage();

            assertThat(e.status()).isEqualTo(500);
            assertThat(e.error()).isEqualTo("operation failed");
        }
    }

    @Nested
    class TheReadOfTheSite {

        @Test
        void needsTheDashboardPermission() {
            repo.grant("site-admin");

            Exchange e = getSite();

            assertThat(e.status()).isEqualTo(403);
            store.verifyNoInteractions();
        }

        @Test
        void aSiteThatSwitchedGeoOffIsRefused403() {
            repo.grant("publish").switchOff(Features.GEO);

            assertThat(getSite().status()).isEqualTo(403);
        }

        @Test
        void aSiteThatSwitchedTheCitationsOffSaysSo() {
            repo.grant("publish").switchOff(CITATIONS);

            Exchange e = getSite();

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.json().getString("type")).isEqualTo("switchedOff");
        }

        @Test
        void aSiteNotConnectedSaysSo() {
            repo.grant("publish");

            assertThat(getSite().json().getBoolean("configured")).isFalse();
        }

        @Test
        void answersTheSiteFiguresAndKeepsTheTopPagesTheCallerCanRead() throws RepositoryException {
            repo.grant("publish");
            connected(true);
            when(repo.page.getDisplayableName()).thenReturn("Home");
            when(repo.edit.getNode("/sites/acme/secret")).thenThrow(new PathNotFoundException("hidden"));
            store.when(() -> CitationStore.site(SiteFixture.SITE)).thenReturn(new JSONObject()
                    .put("citations", 40)
                    .put("topPages", new JSONArray()
                            .put(new JSONObject().put("jcrPath", SiteFixture.PAGE).put("language", "en"))
                            .put(new JSONObject().put("jcrPath", "/sites/acme/secret").put("language", "en"))
                            .put(new JSONObject().put("url", "https://acme.example/unresolved"))));

            JSONObject answer = getSite().json();

            assertThat(answer.getBoolean("configured")).isTrue();
            assertThat(answer.getInt("unresolved")).isEqualTo(2);
            assertThat(answer.getJSONArray("hosts").toList()).containsExactly("acme.example");
            JSONArray top = answer.getJSONObject("site").getJSONArray("topPages");
            assertThat(top.getJSONObject(0).getString("title")).isEqualTo("Home");
            assertThat(top.getJSONObject(0).getString("jcrPath")).isEqualTo(SiteFixture.PAGE);
            // The sync resolved it with a system session; this caller cannot read it, so its path goes.
            assertThat(top.getJSONObject(1).has("jcrPath")).isFalse();
            assertThat(top.getJSONObject(1).has("language")).isFalse();
            assertThat(top.getJSONObject(1).has("title")).isFalse();
            assertThat(top.getJSONObject(2).getString("url")).isEqualTo("https://acme.example/unresolved");
        }

        @Test
        void beforeTheFirstSyncTheSiteIsNull() {
            repo.grant("publish");
            connected(true);

            assertThat(getSite().json().isNull("site")).isTrue();
        }
    }

    @Nested
    class TheGateOfTheSettings {

        @Test
        void theGuestIsRefused401() {
            repo.asGuest().grant("site-admin");

            assertThat(post(ask("status")).status()).isEqualTo(401);
        }

        @Test
        void aCrossSiteCallIsRefused403() {
            repo.grant("site-admin");
            Exchange e = Exchange.post(ask("syncNow")).header("Sec-Fetch-Site", "cross-site");

            servlet.doPost(e.req, e.resp);

            assertThat(e.status()).isEqualTo(403);
            scheduler.verifyNoInteractions();
        }

        @Test
        void aFormPostIsRefused400() {
            repo.grant("site-admin");
            Exchange e = Exchange.post("text/plain", ask("status").toString());

            servlet.doPost(e.req, e.resp);

            assertThat(e.status()).isEqualTo(400);
        }

        @Test
        void aPathOutsideTheSitesIsRefused400() {
            assertThat(post(ask("status").put("path", "/modules")).status()).isEqualTo(400);
        }

        @Test
        void aPublisherWhoIsNotAdministratorIsRefused403() {
            // Binding a site spends the organisation's key: site-admin is the only gate of these routes.
            repo.grant("publish");

            Exchange e = post(ask("status"));

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("site administration required");
        }

        @Test
        void aSiteThatSwitchedTheCitationsOffSaysSo() {
            repo.grant("site-admin").switchOff(CITATIONS);

            Exchange e = post(ask("status"));

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.json().getString("type")).isEqualTo("switchedOff");
        }

        @Test
        void anUnknownActionIsRefused400() {
            repo.grant("site-admin");

            Exchange e = post(ask("deleteAll"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("unknown action");
        }
    }

    @Nested
    class TheSettings {

        @BeforeEach
        void administrator() {
            repo.grant("site-admin");
        }

        @Test
        void statusListsTheConnectionsByIdLabelAndProblemOnly() {
            when(connections.problemOf(connection)).thenReturn("expired key");
            scheduler.when(() -> CitationScheduler.nextRun(SiteFixture.SITE))
                    .thenReturn(Date.from(Instant.parse("2026-12-03T05:30:00Z")));

            JSONObject answer = post(ask("status")).json();

            JSONObject c = answer.getJSONArray("connections").getJSONObject(0);
            assertThat(c.keySet()).containsExactlyInAnyOrder("id", "label", "problem");
            assertThat(c.getString("id")).isEqualTo("acme-org");
            assertThat(c.getString("problem")).isEqualTo("expired key");
            assertThat(answer.getJSONArray("serverNames").toList()).containsExactly("www.acme.example", "acme.example");
            assertThat(answer.getString("nextRun")).isEqualTo("2026-12-03T05:30:00Z");
            assertThat(answer.getJSONObject("limits").getInt("hosts")).isEqualTo(CitationStore.MAX_HOSTS);
            assertThat(answer.getJSONObject("limits").getInt("mappings")).isEqualTo(CitationStore.MAX_MAPPINGS);
            assertThat(answer.getString("status")).isEqualTo(CitationStore.STATUS_DONE);
        }

        @Test
        void aConnectionWithoutAProblemSaysNull() {
            JSONObject answer = post(ask("status")).json();

            assertThat(answer.getJSONArray("connections").getJSONObject(0).isNull("problem")).isTrue();
            assertThat(answer.isNull("nextRun")).isTrue();
        }

        @Test
        void projectsListsTheProjectsOfTheConnection() throws Exception {
            BotRankClient client = mock(BotRankClient.class);
            when(connection.client()).thenReturn(client);
            when(client.projects()).thenReturn(List.of(CitationFixtures.project("p1", "Acme web")));

            JSONObject answer = post(ask("projects").put("connection", "acme-org")).json();

            JSONObject p = answer.getJSONArray("projects").getJSONObject(0);
            assertThat(p.getString("id")).isEqualTo("p1");
            assertThat(p.getString("name")).isEqualTo("Acme web");
        }

        @Test
        void projectsOfAConnectionTheSiteMayNotUseIs404() {
            Exchange e = post(ask("projects").put("connection", "other-org"));

            assertThat(e.status()).isEqualTo(404);
            assertThat(e.error()).isEqualTo("unknown connection");
        }

        @Test
        void projectsSaysWhatBotRankAnswered() throws Exception {
            BotRankClient client = mock(BotRankClient.class);
            when(connection.client()).thenReturn(client);
            when(client.projects()).thenThrow(new BotRankException("unauthorized", 401, "the key was refused"));

            Exchange e = post(ask("projects").put("connection", "acme-org"));

            assertThat(e.status()).isEqualTo(502);
            assertThat(e.json().getString("type")).isEqualTo("unauthorized");
        }

        @Test
        void projectsIsMeteredAtTwentyInTenMinutes() throws Exception {
            BotRankClient client = mock(BotRankClient.class);
            when(connection.client()).thenReturn(client);
            for (int i = 0; i < 20; i++) {
                assertThat(post(ask("projects").put("connection", "acme-org")).status()).isEqualTo(200);
            }

            Exchange e = post(ask("projects").put("connection", "acme-org"));

            assertThat(e.status()).isEqualTo(429);
        }

        private JSONObject save() {
            return ask("save").put("connection", "acme-org").put("project", "p_1-A")
                    .put("hosts", new JSONArray().put("https://WWW.Acme.example/").put("shop.acme.example"))
                    .put("time", "07:15").put("enabled", true);
        }

        @Test
        void saveStoresFoldedHostsAndSchedulesTheDailySync() {
            store.when(() -> CitationStore.saveSettings(any(), any(), any(), any(), anyBoolean(), any(), any()))
                    .thenReturn(CitationFixtures.settings("acme-org", "p_1-A", HOSTS, true, "07:15", "/users/jane"));

            Exchange e = post(save());

            assertThat(e.status()).isEqualTo(200);
            store.verify(() -> CitationStore.saveSettings(SiteFixture.SITE, "acme-org", "p_1-A",
                    List.of("acme.example", "shop.acme.example"), true, "07:15", "/users/jane"));
            scheduler.verify(() -> CitationScheduler.scheduleDaily(SiteFixture.SITE, "07:15", "/users/jane"));
        }

        @Test
        void saveWithTheSyncOffRemovesTheDailySync() {
            store.when(() -> CitationStore.saveSettings(any(), any(), any(), any(), anyBoolean(), any(), any()))
                    .thenReturn(CitationFixtures.settings("acme-org", "p_1-A", HOSTS, false, "06:30", "/users/jane"));

            post(save().put("enabled", false).put("time", "06:30"));

            scheduler.verify(() -> CitationScheduler.unschedule(SiteFixture.SITE));
            scheduler.verify(() -> CitationScheduler.scheduleDaily(any(), any(), any()), never());
        }

        @Test
        void saveTakesHalfPastSixWhenNoTimeIsGiven() {
            store.when(() -> CitationStore.saveSettings(any(), any(), any(), any(), anyBoolean(), any(), any()))
                    .thenReturn(CitationFixtures.settings("acme-org", "p_1-A", HOSTS, false, "06:30", "/users/jane"));
            JSONObject body = save();
            body.remove("time");

            post(body);

            store.verify(() -> CitationStore.saveSettings(any(), any(), any(), any(), anyBoolean(), eq("06:30"), any()));
        }

        @Test
        void aScheduleThatCannotBeInstalledIsSaidAfterTheSave() {
            store.when(() -> CitationStore.saveSettings(any(), any(), any(), any(), anyBoolean(), any(), any()))
                    .thenReturn(CitationFixtures.settings("acme-org", "p_1-A", HOSTS, true, "07:15", "/users/jane"));
            scheduler.when(() -> CitationScheduler.scheduleDaily(any(), any(), any()))
                    .thenThrow(new SchedulerException("store down"));

            Exchange e = post(save());

            assertThat(e.status()).isEqualTo(500);
            assertThat(e.error()).isEqualTo("saved, but the daily sync could not be scheduled");
        }

        @Test
        void saveRefusesAConnectionTheSiteMayNotUse() {
            Exchange e = post(save().put("connection", "other-org"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("unknown connection");
            store.verify(() -> CitationStore.saveSettings(any(), any(), any(), any(), anyBoolean(), any(), any()), never());
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "p 1", "../p", "p/1"})
        void saveRefusesAProjectThatIsNotAnId(String project) {
            Exchange e = post(save().put("project", project));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("invalid project");
        }

        @Test
        void saveRefusesAProjectLongerThanSixtyFour() {
            assertThat(post(save().put("project", "p".repeat(65))).error()).isEqualTo("invalid project");
        }

        @Test
        void saveRefusesAHostThatIsNotOne() {
            Exchange e = post(save().put("hosts", new JSONArray().put("acme.example").put("localhost")));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("invalid host");
        }

        @Test
        void saveNeedsOneHostAtLeast() {
            Exchange e = post(save().put("hosts", new JSONArray()));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("between 1 and 10 hosts");
        }

        @Test
        void saveTakesTenHostsAtMost() {
            JSONArray hosts = new JSONArray();
            for (int i = 0; i <= CitationStore.MAX_HOSTS; i++) {
                hosts.put("h" + i + ".acme.example");
            }

            assertThat(post(save().put("hosts", hosts)).status()).isEqualTo(400);
        }

        @ParameterizedTest
        @ValueSource(strings = {"24:00", "7:15", "07:60", "noon"})
        void saveRefusesATimeThatIsNotHoursAndMinutes(String time) {
            Exchange e = post(save().put("time", time));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("invalid time");
        }

        @Test
        void syncNowStartsOneRunForTheCallerAndAnswers202() {
            connected(true);

            Exchange e = post(ask("syncNow"));

            assertThat(e.status()).isEqualTo(202);
            scheduler.verify(() -> CitationScheduler.runOnce(SiteFixture.SITE, "/users/jane", 0, 1));
        }

        @Test
        void syncNowOfASiteNotConnectedIs400() {
            Exchange e = post(ask("syncNow"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("the site is not connected yet");
            scheduler.verify(() -> CitationScheduler.runOnce(any(), any(), anyLong(), anyInt()), never());
        }

        @Test
        void syncNowWhileASyncRunsIs409() {
            connected(true);
            store.when(() -> CitationStore.status(SiteFixture.SITE))
                    .thenReturn(new JSONObject().put("status", CitationStore.STATUS_RUNNING));

            Exchange e = post(ask("syncNow"));

            assertThat(e.status()).isEqualTo(409);
            scheduler.verify(() -> CitationScheduler.runOnce(any(), any(), anyLong(), anyInt()), never());
        }

        @Test
        void syncNowIsMeteredAtSixInTenMinutes() {
            connected(true);
            for (int i = 0; i < 6; i++) {
                assertThat(post(ask("syncNow")).status()).isEqualTo(202);
            }

            assertThat(post(ask("syncNow")).status()).isEqualTo(429);
        }

        @Test
        void syncNowAndProjectsHaveTheirOwnBudgets() throws Exception {
            connected(true);
            BotRankClient client = mock(BotRankClient.class);
            when(connection.client()).thenReturn(client);
            for (int i = 0; i < 20; i++) {
                post(ask("projects").put("connection", "acme-org"));
            }

            assertThat(post(ask("syncNow")).status()).isEqualTo(202);
        }

        @Test
        void aSyncThatCannotStartIs500() {
            connected(true);
            scheduler.when(() -> CitationScheduler.runOnce(any(), any(), anyLong(), anyInt()))
                    .thenThrow(new SchedulerException("store down"));

            Exchange e = post(ask("syncNow"));

            assertThat(e.status()).isEqualTo(500);
            assertThat(e.error()).isEqualTo("the sync could not start");
        }

        @Test
        void mapBindsACitedUrlOfTheSiteToOneOfItsPages() {
            connected(true);
            store.when(() -> CitationStore.saveMapping(any(), any(), any())).thenReturn(true);

            Exchange e = post(ask("map").put("url", "https://www.acme.example/old-page").put("target", SiteFixture.PAGE));

            assertThat(e.status()).isEqualTo(200);
            store.verify(() -> CitationStore.saveMapping(SiteFixture.SITE, "https://acme.example/old-page",
                    SiteFixture.PAGE + "@en"));
        }

        @Test
        void mapRefusesAUrlOfAnotherHost() {
            connected(true);

            Exchange e = post(ask("map").put("url", "https://evil.example/x").put("target", SiteFixture.PAGE));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("the URL is not on a host of this site");
        }

        @Test
        void mapRefusesATargetOfAnotherSite() throws RepositoryException {
            connected(true);
            org.jahia.services.content.decorator.JCRSiteNode other =
                    mock(org.jahia.services.content.decorator.JCRSiteNode.class);
            when(other.getPath()).thenReturn("/sites/other");
            JCRNodeWrapper foreign = mock(JCRNodeWrapper.class);
            when(foreign.isNodeType("jnt:page")).thenReturn(true);
            when(foreign.getResolveSite()).thenReturn(other);
            when(repo.edit.getNode("/sites/other/home")).thenReturn(foreign);

            Exchange e = post(ask("map").put("url", "https://acme.example/x").put("target", "/sites/other/home"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("the target is not a page of this site");
            store.verify(() -> CitationStore.saveMapping(any(), any(), any()), never());
        }

        @Test
        void mapRefusesATargetTheCallerCannotRead() throws RepositoryException {
            connected(true);
            when(repo.edit.getNode("/sites/acme/secret")).thenThrow(new PathNotFoundException("hidden"));

            Exchange e = post(ask("map").put("url", "https://acme.example/x").put("target", "/sites/acme/secret"));

            assertThat(e.error()).isEqualTo("the target is not a page of this site");
        }

        @Test
        void mapRefusesTheFiveHundredAndFirstMapping() {
            connected(true);
            store.when(() -> CitationStore.saveMapping(any(), any(), any())).thenReturn(false);

            Exchange e = post(ask("map").put("url", "https://acme.example/x").put("target", SiteFixture.PAGE));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("too many mappings");
        }

        @Test
        void unmapRemovesTheMappingOfTheFoldedUrl() {
            Exchange e = post(ask("unmap").put("url", "HTTPS://WWW.ACME.EXAMPLE/old-page"));

            assertThat(e.status()).isEqualTo(200);
            store.verify(() -> CitationStore.saveMapping(SiteFixture.SITE, "https://acme.example/old-page", null));
        }

        @Test
        void unmapRefusesWhatIsNotAUrl() {
            Exchange e = post(ask("unmap").put("url", "javascript:alert(1)"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("invalid URL");
            store.verify(() -> CitationStore.saveMapping(anyString(), anyString(), any()), never());
        }
    }
}
