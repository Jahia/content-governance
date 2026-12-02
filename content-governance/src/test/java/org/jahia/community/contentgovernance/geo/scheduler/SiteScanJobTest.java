package org.jahia.community.contentgovernance.geo.scheduler;

import org.jahia.community.contentgovernance.geo.check.ScanInProgressException;
import org.jahia.community.contentgovernance.geo.check.ScanStore;
import org.jahia.community.contentgovernance.geo.check.SiteScorer;
import org.jahia.community.contentgovernance.geo.util.PublicUrls;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.settings.Features;
import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.jahia.community.contentgovernance.site.SiteRules;
import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.content.decorator.JCRUserNode;
import org.jahia.services.usermanager.JahiaUser;
import org.jahia.services.usermanager.JahiaUserManagerService;
import org.jahia.settings.SettingsBean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;
import org.osgi.framework.ServiceReference;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;

import javax.jcr.PathNotFoundException;
import javax.jcr.RepositoryException;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * One scheduled scan of one site in one language: when it runs, when it steps aside, and when the trigger removes
 * itself because nobody is entitled to it any more.
 */
class SiteScanJobTest {

    private static final String SITE = "/sites/acme";
    private static final String OWNER = "/users/jane";
    private static final String BASE = "https://www.acme.example";

    private final SiteScanJob job = new SiteScanJob();
    private final SettingsBean settings = mock(SettingsBean.class);
    private final JahiaUserManagerService users = mock(JahiaUserManagerService.class);
    private final JCRTemplate template = mock(JCRTemplate.class);
    private final JCRSessionWrapper ownerSession = mock(JCRSessionWrapper.class);
    private final JCRSessionWrapper systemSession = mock(JCRSessionWrapper.class);
    private final JCRSiteNode site = mock(JCRSiteNode.class);
    private final JahiaUser owner = mock(JahiaUser.class);
    private final Bundle bundle = mock(Bundle.class);
    private final BundleContext context = mock(BundleContext.class);
    @SuppressWarnings("unchecked")
    private final ServiceReference<HtmlCheck> pagesReference = mock(ServiceReference.class);
    @SuppressWarnings("unchecked")
    private final ServiceReference<SiteRules> rulesReference = mock(ServiceReference.class);
    private final HtmlCheck pages = mock(HtmlCheck.class);
    private final SiteRules siteRules = mock(SiteRules.class);
    private final JobDataMap data = new JobDataMap();

    private MockedStatic<SettingsBean> settingsBeans;
    private MockedStatic<JahiaUserManagerService> userManagers;
    private MockedStatic<JCRTemplate> templates;
    private MockedStatic<SiteFeatures> features;
    private MockedStatic<PublicUrls> urls;
    private MockedStatic<FrameworkUtil> frameworks;
    private MockedStatic<SiteScorer> scorer;
    private MockedStatic<ScanStore> store;
    private MockedStatic<ScanScheduler> scheduler;

    @BeforeEach
    void setUp() throws Exception {
        settingsBeans = mockStatic(SettingsBean.class);
        userManagers = mockStatic(JahiaUserManagerService.class);
        templates = mockStatic(JCRTemplate.class);
        features = mockStatic(SiteFeatures.class);
        urls = mockStatic(PublicUrls.class);
        frameworks = mockStatic(FrameworkUtil.class);
        scorer = mockStatic(SiteScorer.class);
        store = mockStatic(ScanStore.class);
        scheduler = mockStatic(ScanScheduler.class);

        settingsBeans.when(SettingsBean::getInstance).thenReturn(settings);
        when(settings.isProcessingServer()).thenReturn(true);

        // The owner of the schedule still holds publish on the site.
        userManagers.when(JahiaUserManagerService::getInstance).thenReturn(users);
        JCRUserNode ownerNode = mock(JCRUserNode.class);
        when(ownerNode.getJahiaUser()).thenReturn(owner);
        when(users.lookupUserByPath(OWNER)).thenReturn(ownerNode);
        templates.when(JCRTemplate::getInstance).thenReturn(template);
        when(template.doExecute(eq(owner), eq("default"), any(Locale.class), any()))
                .thenAnswer(call -> call.<JCRCallback<?>>getArgument(3).doInJCR(ownerSession));
        when(template.doExecuteWithSystemSessionAsUser(eq(null), eq("default"), eq(null), any()))
                .thenAnswer(call -> call.<JCRCallback<?>>getArgument(3).doInJCR(systemSession));
        when(ownerSession.getNode(SITE)).thenReturn(site);
        when(systemSession.getNode(SITE)).thenReturn(site);
        when(site.hasPermission("publish")).thenReturn(true);
        when(site.getPath()).thenReturn(SITE);

        features.when(() -> SiteFeatures.isEnabled(SITE, Features.GEO)).thenReturn(true);
        urls.when(() -> PublicUrls.acceptsStoredBase(site, BASE)).thenReturn(true);

        frameworks.when(() -> FrameworkUtil.getBundle(SiteScanJob.class)).thenReturn(bundle);
        when(bundle.getBundleContext()).thenReturn(context);
        when(context.getServiceReference(HtmlCheck.class)).thenReturn(pagesReference);
        when(context.getService(pagesReference)).thenReturn(pages);
        when(context.getServiceReference(SiteRules.class)).thenReturn(rulesReference);
        when(context.getService(rulesReference)).thenReturn(siteRules);

        data.put(SiteScanJob.SITE_PATH, SITE);
        data.put(SiteScanJob.LANGUAGE, "en");
        data.put(SiteScanJob.SCOPE, SITE);
        data.put(SiteScanJob.BASE_URL, BASE);
        data.put(SiteScanJob.USER_KEY, OWNER);
        data.put(SiteScanJob.TIMEOUT_MS, 5000);
        data.put(SiteScanJob.MAX_BYTES, 900_000);
        data.put(SiteScanJob.MAX_PAGES, 300);
    }

    @AfterEach
    void tearDown() {
        for (AutoCloseable c : new AutoCloseable[] {scheduler, store, scorer, frameworks, urls, features, templates,
                userManagers, settingsBeans}) {
            try {
                c.close();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private void run() throws Exception {
        JobDetail detail = new JobDetail("geoScan:_sites_acme:en", "content-governance-geo", SiteScanJob.class);
        detail.setJobDataMap(data);
        JobExecutionContext execution = mock(JobExecutionContext.class);
        when(execution.getJobDetail()).thenReturn(detail);
        job.executeJahiaJob(execution);
    }

    private SiteScorer.Options scanned() {
        ArgumentCaptor<SiteScorer.Options> options = ArgumentCaptor.forClass(SiteScorer.Options.class);
        scorer.verify(() -> SiteScorer.scan(eq(SITE), eq("en"), options.capture()));
        return options.getValue();
    }

    private void assertNotScanned() {
        scorer.verify(() -> SiteScorer.scan(any(), any(), any()), never());
    }

    private void assertTriggerKept() {
        scheduler.verify(() -> ScanScheduler.unschedule(any(), any()), never());
    }

    private void assertTriggerRemoved() {
        scheduler.verify(() -> ScanScheduler.unschedule(SITE, "en"));
    }

    @Nested
    class ARun {

        @Test
        void scansTheSiteWithWhatTheScheduleStored() throws Exception {
            run();

            SiteScorer.Options opts = scanned();
            assertThat(opts.scope).isEqualTo(SITE);
            assertThat(opts.publicBaseUrl).isEqualTo(BASE);
            assertThat(opts.fetchTimeoutMs).isEqualTo(5000);
            assertThat(opts.maxBodyBytes).isEqualTo(900_000);
            assertThat(opts.maxPages).isEqualTo(300);
            assertTriggerKept();
        }

        @Test
        void aScheduleSavedWithoutLimitsTakesTheDefaults() throws Exception {
            data.remove(SiteScanJob.TIMEOUT_MS);
            data.remove(SiteScanJob.MAX_BYTES);
            data.remove(SiteScanJob.MAX_PAGES);

            run();

            SiteScorer.Options opts = scanned();
            assertThat(opts.fetchTimeoutMs).isEqualTo(8000);
            assertThat(opts.maxBodyBytes).isEqualTo(1_500_000);
            assertThat(opts.maxPages).isEqualTo(SiteScanJob.DEFAULT_MAX_PAGES);
        }

        @Test
        void aScheduleWithNoBaseLetsTheScanWorkTheAddressOut() throws Exception {
            data.put(SiteScanJob.BASE_URL, "  ");

            run();

            assertThat(scanned().publicBaseUrl).isEmpty();
            urls.verify(() -> PublicUrls.acceptsStoredBase(any(), any()), never());
        }

        @Test
        void theStoredBaseIsTrimmed() throws Exception {
            data.put(SiteScanJob.BASE_URL, " " + BASE + " ");
            urls.when(() -> PublicUrls.acceptsStoredBase(site, " " + BASE + " ")).thenReturn(true);

            run();

            assertThat(scanned().publicBaseUrl).isEqualTo(BASE);
        }

        @Test
        void releasesTheServicesItBorrowed() throws Exception {
            run();

            verify(context).ungetService(pagesReference);
            verify(context).ungetService(rulesReference);
        }

        @Test
        void runsWithoutTheSiteRulesWhenTheirServiceIsNotStarted() throws Exception {
            when(context.getServiceReference(SiteRules.class)).thenReturn(null);

            run();

            scanned();
            verify(context).ungetService(pagesReference);
        }
    }

    @Nested
    class NoRun {

        @Test
        void onANodeThatIsNotTheProcessingServer() throws Exception {
            // Every node of a cluster fires the trigger; only one may scan, or they overwrite each other.
            when(settings.isProcessingServer()).thenReturn(false);

            run();

            assertNotScanned();
            assertTriggerKept();
            templates.verifyNoInteractions();
        }

        @Test
        void withoutASiteOrALanguage() throws Exception {
            data.remove(SiteScanJob.LANGUAGE);

            run();

            assertNotScanned();
            assertTriggerKept();
        }

        @Test
        void whileTheSiteKeepsGeoOffButTheScheduleStays() throws Exception {
            // Switching GEO back on resumes the scans.
            features.when(() -> SiteFeatures.isEnabled(SITE, Features.GEO)).thenReturn(false);

            run();

            assertNotScanned();
            assertTriggerKept();
        }

        @Test
        void whenTheStoredBaseIsNotOneTheSiteAnswersOn() throws Exception {
            // A scheduled run fetches from nowhere else than the site's own names.
            data.put(SiteScanJob.BASE_URL, "http://169.254.169.254");

            run();

            assertNotScanned();
            assertTriggerKept();
        }

        @Test
        void whenThePageCheckServiceIsNotStarted() throws Exception {
            when(context.getServiceReference(HtmlCheck.class)).thenReturn(null);

            run();

            assertNotScanned();
            assertTriggerKept();
        }
    }

    /** A schedule outlives the rights of whoever saved it, so each run asks again. */
    @Nested
    class TheTriggerRemovesItself {

        @Test
        void whenItHasNoOwner() throws Exception {
            data.remove(SiteScanJob.USER_KEY);

            run();

            assertTriggerRemoved();
            assertNotScanned();
        }

        @Test
        void whenItsOwnerIsGone() throws Exception {
            when(users.lookupUserByPath(OWNER)).thenReturn(null);

            run();

            assertTriggerRemoved();
            assertNotScanned();
        }

        @Test
        void whenItsOwnerNoLongerHoldsPublish() throws Exception {
            when(site.hasPermission("publish")).thenReturn(false);

            run();

            assertTriggerRemoved();
            assertNotScanned();
        }

        @Test
        void whenItsOwnerCanNoLongerReadTheSite() throws Exception {
            when(ownerSession.getNode(SITE)).thenThrow(new PathNotFoundException(SITE));

            run();

            assertTriggerRemoved();
            assertNotScanned();
        }

        @Test
        void whenItsScopeNoLongerResolvesInsideTheSite() throws Exception {
            JCRNodeWrapper moved = mock(JCRNodeWrapper.class);
            when(moved.getPath()).thenReturn("/sites/other/news");
            when(ownerSession.getNode("/sites/acme/news")).thenReturn(moved);
            data.put(SiteScanJob.SCOPE, "/sites/acme/news");

            run();

            assertTriggerRemoved();
            assertNotScanned();
        }

        @Test
        void whenItsScopeIsGone() throws Exception {
            when(ownerSession.getNode("/sites/acme/news")).thenThrow(new PathNotFoundException("gone"));
            data.put(SiteScanJob.SCOPE, "/sites/acme/news");

            run();

            assertTriggerRemoved();
        }

        @Test
        void butNotWhileItsScopeStaysInsideTheSite() throws Exception {
            JCRNodeWrapper news = mock(JCRNodeWrapper.class);
            when(news.getPath()).thenReturn("/sites/acme/news");
            when(ownerSession.getNode("/sites/acme/news")).thenReturn(news);
            data.put(SiteScanJob.SCOPE, "/sites/acme/news");

            run();

            assertTriggerKept();
            assertThat(scanned().scope).isEqualTo("/sites/acme/news");
        }

        @Test
        void theOwnerIsAskedInTheirOwnSession() throws Exception {
            run();

            verify(template).doExecute(eq(owner), eq("default"), eq(Locale.ENGLISH), any());
        }
    }

    @Nested
    class AFailedRun {

        @Test
        void stepsAsideForAScanAlreadyRunningWithoutMarkingItFailed() throws Exception {
            // An editor scans by hand right now; marking the run failed would destroy its state.
            scorer.when(() -> SiteScorer.scan(anyString(), anyString(), any()))
                    .thenThrow(new ScanInProgressException(SITE, "en"));

            run();

            store.verify(() -> ScanStore.failRun(any(), any(), any()), never());
            assertTriggerKept();
        }

        @Test
        void isRecordedAsFailedSoTheDashboardStopsSayingRunning() {
            scorer.when(() -> SiteScorer.scan(anyString(), anyString(), any()))
                    .thenThrow(new RepositoryException("disk full"));

            assertThatThrownBy(SiteScanJobTest.this::run).isInstanceOf(RepositoryException.class);

            store.verify(() -> ScanStore.failRun(SITE, "en", "scan failed"));
            verify(context).ungetService(pagesReference);
            verify(context).ungetService(rulesReference);
        }
    }
}
