package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The stored state of the GEO scans: what the dashboard reads in one call, the guard against two runs of one
 * site and language, and the schedules the module reinstalls at start.
 */
class ScanStoreTest {

    private static final String SITE = "/sites/acme";
    private static final String STORE = SITE + "/geo-readiness";

    @Test
    void aSiteNeverScannedReadsAsIdleWithItsDefaults() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            JSONObject out = ScanStore.read(SITE, "en");

            assertThat(out.getString("cron")).isEmpty();
            assertThat(out.getBoolean("enabled")).isFalse();
            assertThat(out.getString("scope")).isEmpty();
            assertThat(out.getString("baseUrl")).isEmpty();
            assertThat(out.getInt("staleDays")).isZero();
            assertThat(out.isNull("schemaMap")).isTrue();
            assertThat(out.getString("language")).isEqualTo("en");
            assertThat(out.getJSONObject("run").getString("status")).isEqualTo(ScanStore.STATUS_IDLE);
            assertThat(out.getJSONObject("run").has("aggregate")).isFalse();
            assertThat(out.has("sitemap")).isFalse();
            // The store is made on the first read, kept out of live and private to the module.
            FakeRepository.Node store = repo.get(FakeRepository.DEFAULT, STORE);
            assertThat(store.is("jmix:nolive")).isTrue();
            assertThat(repo.sessions()).containsOnly("default/null");
        }
    }

    @Test
    void theScheduleIsStoredTrimmedAndReadBack() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            ScanStore.saveConfig(SITE, " 0 0 3 * * ? ", true, " /sites/acme/home/news ", " https://acme.example ", null);
            JSONObject out = ScanStore.read(SITE, "en");

            assertThat(out.getString("cron")).isEqualTo("0 0 3 * * ?");
            assertThat(out.getBoolean("enabled")).isTrue();
            assertThat(out.getString("scope")).isEqualTo("/sites/acme/home/news");
            assertThat(out.getString("baseUrl")).isEqualTo("https://acme.example");
            assertThat(repo.get(FakeRepository.DEFAULT, STORE).prop("geoUserKey")).isEqualTo("");
            ScanStore.saveConfig(SITE, null, false, null, null, "/users/jane");
            assertThat(ScanStore.read(SITE, "en").getString("cron")).isEmpty();
            assertThat(repo.saves()).isEqualTo(2);
        }
    }

    @Test
    void aRunIsClaimedOnceAndItsAggregateBecomesThePreviousOneOfTheNextRun() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            assertThat(ScanStore.tryBeginRun(SITE, "en", 40)).isTrue();
            // A double click on "Scan now": refused, nothing written.
            assertThat(ScanStore.tryBeginRun(SITE, "en", 40)).isFalse();
            ScanStore.progress(SITE, "en", 25);
            JSONObject running = ScanStore.read(SITE, "en").getJSONObject("run");
            assertThat(running.getString("status")).isEqualTo(ScanStore.STATUS_RUNNING);
            assertThat(running.getLong("pagesDone")).isEqualTo(25);
            assertThat(running.getLong("pagesTotal")).isEqualTo(40);
            assertThat(running.getString("message")).isEmpty();
            assertThat(running.isNull("finishedAt")).isTrue();

            ScanStore.finishRun(SITE, "en", new JSONObject().put("percent", 70), new JSONArray().put("x"));
            JSONObject done = ScanStore.read(SITE, "en").getJSONObject("run");
            assertThat(done.getString("status")).isEqualTo(ScanStore.STATUS_DONE);
            assertThat(done.getJSONObject("aggregate").getInt("percent")).isEqualTo(70);
            assertThat(done.getJSONArray("failures").toList()).containsExactly("x");
            assertThat(done.isNull("previous")).isTrue();
            assertThat(done.getString("finishedAt")).isNotEmpty();

            // Another language is another run.
            assertThat(ScanStore.tryBeginRun(SITE, "zh_CN", 3)).isTrue();
            assertThat(repo.get(FakeRepository.DEFAULT, STORE + "/zh_CN")).isNotNull();

            assertThat(ScanStore.tryBeginRun(SITE, "en", 41)).isTrue();
            JSONObject next = ScanStore.read(SITE, "en").getJSONObject("run");
            assertThat(next.getJSONObject("previous").getInt("percent")).isEqualTo(70);
            assertThat(next.getLong("pagesDone")).isZero();
        }
    }

    @Test
    void aRunOlderThanSixHoursIsReadAsInterruptedAndMayBeReplaced() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            Calendar started = Calendar.getInstance();
            started.add(Calendar.HOUR_OF_DAY, -7);
            repo.edit(STORE + "/en", "nt:unstructured").prop("geoStatus", "running").prop("geoStartedAt", started)
                    .prop("geoMessage", "half way");

            JSONObject run = ScanStore.read(SITE, "en").getJSONObject("run");

            assertThat(run.getString("status")).isEqualTo(ScanStore.STATUS_FAILED);
            assertThat(run.getString("message")).isEqualTo("interrupted");
            assertThat(ScanStore.tryBeginRun(SITE, "en", 1)).isTrue();
        }
    }

    @Test
    void aRunWithNoStartDateIsAbandonedAndARecentOneIsNot() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en", "fr");
            repo.edit(STORE + "/en", "nt:unstructured").prop("geoStatus", "running");
            Calendar started = Calendar.getInstance();
            started.add(Calendar.HOUR_OF_DAY, -5);
            repo.edit(STORE + "/fr", "nt:unstructured").prop("geoStatus", "running").prop("geoStartedAt", started);

            assertThat(ScanStore.read(SITE, "en").getJSONObject("run").getString("status")).isEqualTo("failed");
            assertThat(ScanStore.read(SITE, "fr").getJSONObject("run").getString("status")).isEqualTo("running");
            assertThat(ScanStore.tryBeginRun(SITE, "fr", 1)).isFalse();
        }
    }

    @Test
    void aFailedRunKeepsItsMessage() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            ScanStore.tryBeginRun(SITE, "en", 1);

            ScanStore.failRun(SITE, "en", "The scan failed");
            JSONObject run = ScanStore.read(SITE, "en").getJSONObject("run");
            assertThat(run.getString("status")).isEqualTo(ScanStore.STATUS_FAILED);
            assertThat(run.getString("message")).isEqualTo("The scan failed");

            ScanStore.failRun(SITE, "en", null);
            assertThat(ScanStore.read(SITE, "en").getJSONObject("run").getString("message")).isEmpty();
        }
    }

    @Test
    void aLanguageThatIsNotOneIsStoredUnderUnd() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            ScanStore.progress(SITE, "../../x", 3);
            ScanStore.progress(SITE, " ", 4);
            ScanStore.progress(SITE, null, 5);

            assertThat(repo.get(FakeRepository.DEFAULT, STORE + "/und").prop("geoPagesDone")).isEqualTo(5L);
            assertThat(repo.get(FakeRepository.DEFAULT, SITE + "/x")).isNull();
        }
    }

    @Test
    void theReportsBesideTheScoreAreReadBackWithTheScanState() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");

            ScanStore.saveSitemap(SITE, "en", new JSONObject().put("present", true));
            ScanStore.saveLinks(SITE, "en", new JSONObject().put("orphans", 2));
            ScanStore.saveVanity(SITE, "en", new JSONObject().put("agrees", true));
            ScanStore.saveLlms(SITE, "en", new JSONObject().put("current", false));
            ScanStore.saveFreshness(SITE, "en", new JSONObject().put("stale", 1), 90);
            ScanStore.saveSchemaMap(SITE, new JSONObject().put("jnt:news", "NewsArticle"));
            JSONObject out = ScanStore.read(SITE, "en");

            assertThat(out.getJSONObject("sitemap").getBoolean("present")).isTrue();
            assertThat(out.getString("sitemapCheckedAt")).isNotEmpty();
            assertThat(out.getJSONObject("links").getInt("orphans")).isEqualTo(2);
            assertThat(out.getJSONObject("vanity").getBoolean("agrees")).isTrue();
            assertThat(out.getJSONObject("llms").getBoolean("current")).isFalse();
            assertThat(out.getJSONObject("freshness").getInt("stale")).isEqualTo(1);
            // The threshold is the site's, not the language's.
            assertThat(out.getInt("staleDays")).isEqualTo(90);
            assertThat(ScanStore.read(SITE, "fr").getInt("staleDays")).isEqualTo(90);
            assertThat(out.getJSONObject("schemaMap").getString("jnt:news")).isEqualTo("NewsArticle");
            // Nothing measured in French: the reports are absent rather than empty.
            assertThat(ScanStore.read(SITE, "fr").has("links")).isFalse();
        }
    }

    @Test
    void aStoredValueThatIsNotJsonReadsAsNull() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.edit(STORE + "/en", "nt:unstructured").prop("geoAggregate", "{broken").prop("geoLinks", "[1,2]");

            JSONObject out = ScanStore.read(SITE, "en");

            assertThat(out.getJSONObject("run").isNull("aggregate")).isTrue();
            assertThat(out.getJSONArray("links").length()).isEqualTo(2);
        }
    }

    @Test
    void theWrittenReportIsReadBackOnlyAsAnObject() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en", "fr");

            assertThat(ScanStore.readReport(SITE, "en")).isNull();
            ScanStore.saveReport(SITE, "en", new JSONObject().put("summary", "Readable."));
            assertThat(ScanStore.readReport(SITE, "en").getString("summary")).isEqualTo("Readable.");
            assertThat(ScanStore.readReport(SITE, "fr")).isNull();
            repo.edit(STORE + "/fr", "nt:unstructured").prop("geoReport", "[]");
            assertThat(ScanStore.readReport(SITE, "fr")).isNull();
        }
    }

    @Test
    void schedulesListOneEntryPerScannedLanguageOfEachEnabledSite() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en", "zh_CN");
            repo.edit(STORE, "nt:unstructured").prop("geoCron", "0 0 3 * * ?").prop("geoEnabled", true)
                    .prop("geoScope", "/sites/acme/home").prop("geoBaseUrl", "https://acme.example")
                    .prop("geoUserKey", "/users/jane");
            repo.edit(STORE + "/en", "nt:unstructured");
            repo.edit(STORE + "/zh_CN", "nt:unstructured");
            // Not a language: the ACL node of the store.
            repo.edit(STORE + "/j:acl", "jnt:acl");
            repo.site("off", "en");
            repo.edit("/sites/off/geo-readiness", "nt:unstructured").prop("geoCron", "0 0 3 * * ?")
                    .prop("geoEnabled", false);
            repo.edit("/sites/off/geo-readiness/en", "nt:unstructured");
            repo.site("nocron", "en");
            repo.edit("/sites/nocron/geo-readiness", "nt:unstructured").prop("geoEnabled", true);
            repo.edit("/sites/nocron/geo-readiness/en", "nt:unstructured");
            repo.edit("/sites/folder/geo-readiness/en", "nt:unstructured");

            List<ScanStore.Schedule> schedules = ScanStore.schedules();

            assertThat(schedules).extracting(s -> s.language).containsExactly("en", "zh_CN");
            ScanStore.Schedule en = schedules.get(0);
            assertThat(en.sitePath).isEqualTo(SITE);
            assertThat(en.cron).isEqualTo("0 0 3 * * ?");
            assertThat(en.scope).isEqualTo("/sites/acme/home");
            assertThat(en.baseUrl).isEqualTo("https://acme.example");
            assertThat(en.userKey).isEqualTo("/users/jane");
        }
    }

    @Test
    void anInstanceWithNoSitesHasNoSchedule() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            assertThat(ScanStore.schedules()).isEmpty();
            assertThat(ScanStore.protectAll()).isZero();
        }
    }

    @Test
    void protectAllSwitchesOffWhatAStoreSetUpForTheFirstTimeHeldAndOnlyThen() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            FakeRepository.Node settings = repo.edit(SITE + "/content-governance", "nt:unstructured");
            FakeRepository.Node store = repo.edit(STORE, "nt:unstructured").prop("geoEnabled", true)
                    .prop("geoCron", "0 0 3 * * ?");
            FakeRepository.Node en = repo.edit(STORE + "/en", "nt:unstructured");
            FakeRepository.Node botrank = repo.edit(STORE + "/botrank", "nt:unstructured").prop("brEnabled", true);
            repo.site("done", "en");
            FakeRepository.Node kept = repo.edit("/sites/done/geo-readiness", "nt:unstructured")
                    .prop("geoEnabled", true).makePrivate();

            assertThat(ScanStore.protectAll()).isZero();

            assertThat(settings.isPrivate()).isTrue();
            assertThat(store.isPrivate()).isTrue();
            assertThat(store.prop("geoEnabled")).isEqualTo(false);
            assertThat((String) en.prop("geoMessage")).startsWith("The schedule was switched off");
            assertThat(botrank.prop("brEnabled")).isEqualTo(false);
            assertThat(botrank.prop("brStatus")).isEqualTo("failed");
            // A store that was already private keeps its schedule.
            assertThat(kept.prop("geoEnabled")).isEqualTo(true);
            assertThat(repo.saves()).isEqualTo(1);

            // The second start finds nothing to do.
            store.prop("geoEnabled", true);
            assertThat(ScanStore.protectAll()).isZero();
            assertThat(store.prop("geoEnabled")).isEqualTo(true);
            assertThat(repo.saves()).isEqualTo(1);
        }
    }
}
