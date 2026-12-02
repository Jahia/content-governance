package org.jahia.community.contentgovernance.geo.botrank;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import javax.jcr.PathNotFoundException;
import java.util.Calendar;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The BotRank binding of a site and the figures of its last sync, as the settings panel, the drawer and the
 * dashboard read them back.
 */
class CitationStoreTest {

    private static final String SITE = "/sites/acme";
    private static final String NODE = SITE + "/geo-readiness/botrank";

    @Test
    void aSiteNeverBoundHasEmptySettingsAndAnIdleStatus() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            CitationStore.Settings s = CitationStore.settings(SITE);
            JSONObject status = CitationStore.status(SITE);

            assertThat(s.connection).isEmpty();
            assertThat(s.project).isEmpty();
            assertThat(s.hosts).isEmpty();
            assertThat(s.enabled).isFalse();
            assertThat(s.time).as("the default hour of the daily sync").isEqualTo("06:30");
            assertThat(s.isComplete()).isFalse();
            assertThat(status.getString("status")).isEqualTo(CitationStore.STATUS_IDLE);
            assertThat(status.isNull("startedAt")).isTrue();
            assertThat(status.isNull("latestAnswerAt")).isTrue();
            assertThat(status.getInt("citedPages")).isZero();
            assertThat(status.getJSONArray("unresolved").length()).isZero();
            assertThat(status.getJSONObject("mappings").length()).isZero();
            assertThat(CitationStore.site(SITE)).isNull();
            assertThat(CitationStore.page(SITE, SITE + "/home", "en")).isNull();
            // The store and its botrank node are made on the first read, out of live and private to the module.
            assertThat(repo.get(FakeRepository.DEFAULT, SITE + "/geo-readiness").is("jmix:nolive")).isTrue();
            assertThat(repo.get(FakeRepository.DEFAULT, SITE + "/geo-readiness").isPrivate()).isTrue();
            assertThat(repo.get(FakeRepository.DEFAULT, NODE)).isNotNull();
        }
    }

    @Test
    void savedSettingsAreReadBackAndAnHourThatIsNotOneFallsBackToTheDefault() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            CitationStore.Settings saved = CitationStore.saveSettings(SITE, "acme", "2188",
                    List.of("acme.com", "fr.acme.com"), true, "07:15", "/users/jane");

            assertThat(saved.connection).isEqualTo("acme");
            assertThat(saved.project).isEqualTo("2188");
            assertThat(saved.hosts).containsExactly("acme.com", "fr.acme.com");
            assertThat(saved.enabled).isTrue();
            assertThat(saved.time).isEqualTo("07:15");
            assertThat(saved.owner).isEqualTo("/users/jane");
            assertThat(saved.isComplete()).isTrue();
            JSONObject status = CitationStore.status(SITE);
            assertThat(status.getJSONArray("hosts").toList()).containsExactly("acme.com", "fr.acme.com");
            assertThat(status.getBoolean("enabled")).isTrue();

            assertThat(CitationStore.saveSettings(SITE, "acme", "2188", List.of("acme.com"), true, "7h", "")
                    .time).isEqualTo("06:30");
        }
    }

    @Test
    void settingsWithNoHostOrNoProjectAreNotComplete() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            assertThat(CitationStore.saveSettings(SITE, "acme", "2188", List.of(), true, "06:30", "").isComplete()).isFalse();
            assertThat(CitationStore.saveSettings(SITE, "acme", "", List.of("a.com"), true, "06:30", "").isComplete()).isFalse();
            assertThat(CitationStore.saveSettings(SITE, "", "1", List.of("a.com"), true, "06:30", "").isComplete()).isFalse();
        }
    }

    @Test
    void aMappingIsAddedReplacedAndRemovedWithinItsBound() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            assertThat(CitationStore.saveMapping(SITE, "acme.com/legacy", SITE + "/home@en")).isTrue();
            assertThat(CitationStore.saveMapping(SITE, "acme.com/legacy", SITE + "/home/about@en")).isTrue();
            assertThat(CitationStore.settings(SITE).mappings.getString("acme.com/legacy")).isEqualTo(SITE + "/home/about@en");
            assertThat(CitationStore.saveMapping(SITE, "acme.com/legacy", null)).isTrue();
            assertThat(CitationStore.status(SITE).getJSONObject("mappings").length()).isZero();

            JSONObject full = new JSONObject();
            for (int i = 0; i < CitationStore.MAX_MAPPINGS; i++) {
                full.put("u" + i, SITE + "/home@en");
            }
            repo.get(FakeRepository.DEFAULT, NODE).prop("brMappings", full.toString());
            assertThat(CitationStore.saveMapping(SITE, "one-more", SITE + "/home@en")).isFalse();
            // Changing a mapping that exists is not adding one.
            assertThat(CitationStore.saveMapping(SITE, "u0", SITE + "/home/about@en")).isTrue();
        }
    }

    @Test
    void aSyncIsClaimedOnceUntilItIsTwoHoursOldAndTheHeartbeatKeepsItAlive() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            assertThat(CitationStore.tryBegin(SITE)).isTrue();
            assertThat(CitationStore.tryBegin(SITE)).isFalse();
            assertThat(CitationStore.status(SITE).getString("status")).isEqualTo(CitationStore.STATUS_RUNNING);

            Calendar old = Calendar.getInstance();
            old.add(Calendar.HOUR_OF_DAY, -3);
            repo.get(FakeRepository.DEFAULT, NODE).prop("brStartedAt", old);
            CitationStore.heartbeat(SITE);
            assertThat(CitationStore.tryBegin(SITE)).as("the heartbeat said it is alive").isFalse();

            repo.get(FakeRepository.DEFAULT, NODE).prop("brStartedAt", old);
            assertThat(CitationStore.tryBegin(SITE)).as("a run that stopped beating is dead").isTrue();
        }
    }

    @Test
    void aFinishedSyncReplacesEveryPageAndRecordsWhatTheDashboardShows() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            CitationStore.tryBegin(SITE);
            CitationStore.finish(SITE, List.of(new JSONObject().put("jcrPath", SITE + "/old").put("language", "en")),
                    new JSONArray(), null, "", new JSONObject());

            JSONObject home = new JSONObject().put("jcrPath", SITE + "/home").put("language", "zh_CN").put("citations", 7);
            CitationStore.finish(SITE, List.of(home),
                    new JSONArray().put(new JSONObject().put("url", "https://acme.com/x").put("citations", 2)),
                    "2026-11-30T06:00:00Z", "1 page(s) kept their totals only", new JSONObject().put("visibility", 42));

            JSONObject status = CitationStore.status(SITE);
            assertThat(status.getString("status")).isEqualTo(CitationStore.STATUS_DONE);
            assertThat(status.getString("syncedAt")).isNotEmpty();
            assertThat(status.getString("latestAnswerAt")).isEqualTo("2026-11-30T06:00:00Z");
            assertThat(status.getString("message")).isEqualTo("1 page(s) kept their totals only");
            assertThat(status.getInt("citedPages")).isEqualTo(1);
            assertThat(status.getJSONArray("unresolved").getJSONObject(0).getInt("citations")).isEqualTo(2);
            assertThat(CitationStore.site(SITE).getInt("visibility")).isEqualTo(42);
            assertThat(CitationStore.page(SITE, SITE + "/home", "zh_CN").getInt("citations")).isEqualTo(7);
            // Keyed by path and language: the English page was not cited.
            assertThat(CitationStore.page(SITE, SITE + "/home", "en")).isNull();
            assertThat(CitationStore.page(SITE, SITE + "/old", "en")).as("replaced as a whole").isNull();
        }
    }

    @Test
    void aFailedOrPostponedSyncKeepsThePagesOfTheLastOne() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            CitationStore.finish(SITE, List.of(new JSONObject().put("jcrPath", SITE + "/home").put("language", "en")),
                    new JSONArray(), null, "", new JSONObject());

            CitationStore.fail(SITE, "the API key was revoked");
            assertThat(CitationStore.status(SITE).getString("status")).isEqualTo(CitationStore.STATUS_FAILED);
            assertThat(CitationStore.status(SITE).getString("message")).isEqualTo("the API key was revoked");
            assertThat(CitationStore.page(SITE, SITE + "/home", "en")).isNotNull();

            CitationStore.postpone(SITE, "BotRank is still collecting answers");
            assertThat(CitationStore.status(SITE).getString("status")).isEqualTo(CitationStore.STATUS_IDLE);
            assertThat(CitationStore.page(SITE, SITE + "/home", "en")).isNotNull();
        }
    }

    @Test
    void disablingStopsTheDailySyncAndSaysWhy() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            CitationStore.saveSettings(SITE, "acme", "1", List.of("acme.com"), true, "06:30", "/users/jane");

            CitationStore.disable(SITE, "the owner lost site-admin");

            assertThat(CitationStore.settings(SITE).enabled).isFalse();
            JSONObject status = CitationStore.status(SITE);
            assertThat(status.getString("status")).isEqualTo(CitationStore.STATUS_FAILED);
            assertThat(status.getString("message")).isEqualTo("the owner lost site-admin");
        }
    }

    @Test
    void aStoredValueThatIsNotJsonReadsAsNothing() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.edit(NODE, "nt:unstructured").prop("brSite", "[1]").prop("brUnresolved", "{oops")
                    .prop("brMappings", "[]");

            assertThat(CitationStore.site(SITE)).isNull();
            assertThat(CitationStore.status(SITE).getJSONArray("unresolved").length()).isZero();
            assertThat(CitationStore.settings(SITE).mappings.length()).isZero();
        }
    }

    @Test
    void onlyASitePathOfOneSegmentIsAccepted() {
        for (String bad : new String[]{null, "/sites/acme/home", "/sites/../x", "/content", "/sites/"}) {
            assertThatThrownBy(() -> CitationStore.settings(bad)).isInstanceOf(PathNotFoundException.class);
        }
    }

    @Test
    void scheduledListsTheEnabledAndCompleteSitesOnly() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.site("draft", "en");
            repo.site("off", "en");
            CitationStore.saveSettings(SITE, "acme", "1", List.of("acme.com"), true, "05:00", "/users/jane");
            CitationStore.saveSettings("/sites/draft", "acme", "", List.of("acme.com"), true, "05:00", "");
            CitationStore.saveSettings("/sites/off", "acme", "1", List.of("acme.com"), false, "05:00", "");
            repo.edit("/sites/folder/geo-readiness/botrank", "nt:unstructured").prop("brEnabled", true);

            List<CitationStore.Scheduled> scheduled = CitationStore.scheduled();

            assertThat(scheduled).extracting(s -> s.sitePath).containsExactly(SITE);
            assertThat(scheduled.get(0).time).isEqualTo("05:00");
            assertThat(scheduled.get(0).owner).isEqualTo("/users/jane");
        }
    }

    @Test
    void anInstanceWithNoSitesHasNothingScheduled() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            assertThat(CitationStore.scheduled()).isEmpty();
        }
    }

    @Test
    void aPageEntryIsNamedByAHashSoAnyPathAndLanguageFitOneSegment() {
        String name = CitationStore.pageName("/sites/acme/home/a page/ü", "zh_CN");

        assertThat(name).matches("p[0-9a-f]{64}");
        assertThat(CitationStore.pageName("/sites/acme/home", "en")).isNotEqualTo(CitationStore.pageName("/sites/acme/home", "fr"));
        assertThat(CitationStore.isLanguage("zh_CN")).isTrue();
        assertThat(CitationStore.isLanguage("../x")).isFalse();
    }
}
