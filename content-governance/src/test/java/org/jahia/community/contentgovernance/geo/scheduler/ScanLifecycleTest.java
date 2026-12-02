package org.jahia.community.contentgovernance.geo.scheduler;

import org.jahia.community.contentgovernance.geo.check.ScanFixtures;
import org.jahia.community.contentgovernance.geo.check.ScanStore;
import org.jahia.community.contentgovernance.geo.config.GeoReadinessConfigService;
import org.jahia.settings.SettingsBean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.quartz.JobDataMap;

import javax.jcr.RepositoryException;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The scan triggers live as long as the bundle: removed when it stops, because a durable trigger would name a
 * class the framework replaced, and put back from the schedules stored in the repository when it starts. Only
 * the processing server does either: the Quartz store is shared by the whole cluster.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ScanLifecycleTest {

    @Mock
    private GeoReadinessConfigService config;
    @InjectMocks
    private ScanLifecycle lifecycle;

    private final SettingsBean settings = mock(SettingsBean.class);
    private MockedStatic<SettingsBean> settingsBeans;
    private MockedStatic<ScanStore> store;
    private MockedStatic<ScanScheduler> scheduler;

    @BeforeEach
    void setUp() {
        settingsBeans = mockStatic(SettingsBean.class);
        settingsBeans.when(SettingsBean::getInstance).thenReturn(settings);
        store = mockStatic(ScanStore.class);
        scheduler = mockStatic(ScanScheduler.class);
        scheduler.when(() -> ScanScheduler.isValidCron(any())).thenCallRealMethod();
        when(config.getFetchTimeoutMs()).thenReturn(5000);
        when(config.getMaxBodyBytes()).thenReturn(900_000);
    }

    @AfterEach
    void tearDown() {
        scheduler.close();
        store.close();
        settingsBeans.close();
    }

    private void processing(boolean processing) {
        when(settings.isProcessingServer()).thenReturn(processing);
    }

    @Test
    void aBrowsingNodeRestoresNothing() {
        processing(false);

        lifecycle.activate();

        store.verifyNoInteractions();
        scheduler.verifyNoInteractions();
    }

    @Test
    void aBrowsingNodeNeverRemovesTheTriggersOfTheCluster() {
        // Unguarded, every restart of a browsing node deleted every site's nightly scan from the shared store.
        processing(false);

        lifecycle.deactivate();

        scheduler.verify(ScanScheduler::unscheduleAll, never());
    }

    @Test
    void theProcessingServerRemovesItsTriggersWhenTheBundleStops() {
        processing(true);

        lifecycle.deactivate();

        scheduler.verify(ScanScheduler::unscheduleAll);
    }

    @Test
    void theProcessingServerProtectsTheStoresThenReinstallsEachStoredSchedule() {
        processing(true);
        store.when(ScanStore::schedules).thenReturn(List.of(
                ScanFixtures.schedule("/sites/acme", "en", "0 0 3 * * ?", "/sites/acme/news", "https://acme.example",
                        "/users/jane"),
                ScanFixtures.schedule("/sites/beta", "fr", "0 30 2 * * ?", "/sites/beta", "", "/users/john")));

        lifecycle.activate();

        store.verify(ScanStore::protectAll);
        ArgumentCaptor<JobDataMap> data = ArgumentCaptor.forClass(JobDataMap.class);
        scheduler.verify(() -> ScanScheduler.schedule(eq("/sites/acme"), eq("en"), eq("0 0 3 * * ?"), data.capture()));
        scheduler.verify(() -> ScanScheduler.schedule(eq("/sites/beta"), eq("fr"), eq("0 30 2 * * ?"), any()));
        JobDataMap job = data.getValue();
        assertThat(job.getString(SiteScanJob.SITE_PATH)).isEqualTo("/sites/acme");
        assertThat(job.getString(SiteScanJob.LANGUAGE)).isEqualTo("en");
        assertThat(job.getString(SiteScanJob.SCOPE)).isEqualTo("/sites/acme/news");
        assertThat(job.getString(SiteScanJob.BASE_URL)).isEqualTo("https://acme.example");
        assertThat(job.getString(SiteScanJob.USER_KEY)).isEqualTo("/users/jane");
        // The fetch limits a restored trigger runs with are today's, not the ones of the day it was saved.
        assertThat(job.getInt(SiteScanJob.TIMEOUT_MS)).isEqualTo(5000);
        assertThat(job.getInt(SiteScanJob.MAX_BYTES)).isEqualTo(900_000);
        assertThat(job.getInt(SiteScanJob.MAX_PAGES)).isEqualTo(SiteScanJob.DEFAULT_MAX_PAGES);
    }

    @Test
    void aStoredScheduleWithAnInvalidExpressionIsSkippedAndTheOthersComeBack() {
        processing(true);
        store.when(ScanStore::schedules).thenReturn(List.of(
                ScanFixtures.schedule("/sites/acme", "en", "every night", "", "", "/users/jane"),
                ScanFixtures.schedule("/sites/beta", "fr", "0 30 2 * * ?", "", "", "/users/john")));

        lifecycle.activate();

        scheduler.verify(() -> ScanScheduler.schedule(eq("/sites/acme"), anyString(), anyString(), any()), never());
        scheduler.verify(() -> ScanScheduler.schedule(eq("/sites/beta"), eq("fr"), eq("0 30 2 * * ?"), any()));
    }

    @Test
    void aSiteThatCannotBeProtectedNeverKeepsTheSchedulesFromComingBack() {
        processing(true);
        store.when(ScanStore::protectAll).thenThrow(new RepositoryException("one site is broken"));
        store.when(ScanStore::schedules).thenReturn(List.of(
                ScanFixtures.schedule("/sites/acme", "en", "0 0 3 * * ?", "", "", "/users/jane")));

        lifecycle.activate();

        scheduler.verify(() -> ScanScheduler.schedule(eq("/sites/acme"), eq("en"), anyString(), any()));
    }

    @Test
    void aRestoreThatFailsNeverStopsTheBundle() {
        // The dashboard works without a trigger, and saving the schedule again reinstalls it.
        processing(true);
        store.when(ScanStore::schedules).thenThrow(new RepositoryException("repository down"));

        lifecycle.activate();

        scheduler.verify(() -> ScanScheduler.schedule(any(), any(), any(), any()), never());
    }
}
