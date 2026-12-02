package org.jahia.community.contentgovernance.geo.scheduler;

import org.jahia.services.SpringContextSingleton;
import org.jahia.services.scheduler.SchedulerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.quartz.CronTrigger;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.Trigger;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * One cron trigger per site and language in Jahia's Quartz scheduler, named after both, so saving a schedule
 * replaces exactly that trigger and leaves every other site alone.
 */
class ScanSchedulerTest {

    private static final String GROUP = "content-governance-geo";
    private static final String NAME = "geoScan:_sites_acme:en";

    private final Scheduler quartz = mock(Scheduler.class);
    private final SchedulerService service = mock(SchedulerService.class);
    private MockedStatic<SpringContextSingleton> spring;

    @BeforeEach
    void setUp() {
        spring = mockStatic(SpringContextSingleton.class);
        spring.when(() -> SpringContextSingleton.getBean("SchedulerService")).thenReturn(service);
        when(service.getScheduler()).thenReturn(quartz);
    }

    @AfterEach
    void tearDown() {
        spring.close();
    }

    @Test
    void theTriggerIsNamedAfterTheSiteAndTheLanguage() {
        assertThat(ScanScheduler.triggerName("/sites/acme", "en")).isEqualTo(NAME);
        assertThat(ScanScheduler.triggerName("/sites/acme", "pt_BR")).isEqualTo("geoScan:_sites_acme:pt_BR");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0 0 3 * * ?", " 0 30 2 ? * MON-FRI ", "0 0 3 * * ? 2027"})
    void aQuartzExpressionIsValid(String cron) {
        assertThat(ScanScheduler.isValidCron(cron)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "every night", "0 3 * * *", "0 0 25 * * ?"})
    void anythingElseIsRefusedBeforeItIsStored(String cron) {
        // Five fields is the Unix form, which Quartz refuses: it wants seconds first.
        assertThat(ScanScheduler.isValidCron(cron)).isFalse();
    }

    @Test
    void scheduleReplacesTheTriggerOfTheSiteAndLanguage() throws Exception {
        when(quartz.getTrigger(NAME, GROUP)).thenReturn(mock(Trigger.class));
        when(quartz.getJobDetail(NAME, GROUP)).thenReturn(mock(JobDetail.class));
        JobDataMap data = new JobDataMap();
        data.put(SiteScanJob.SITE_PATH, "/sites/acme");

        ScanScheduler.schedule("/sites/acme", "en", "0 0 3 * * ?", data);

        InOrder order = inOrder(quartz);
        order.verify(quartz).unscheduleJob(NAME, GROUP);
        order.verify(quartz).deleteJob(NAME, GROUP);
        ArgumentCaptor<JobDetail> job = ArgumentCaptor.forClass(JobDetail.class);
        order.verify(quartz).addJob(job.capture(), eq(true));
        ArgumentCaptor<Trigger> trigger = ArgumentCaptor.forClass(Trigger.class);
        order.verify(quartz).scheduleJob(trigger.capture());

        assertThat(job.getValue().getName()).isEqualTo(NAME);
        assertThat(job.getValue().getGroup()).isEqualTo(GROUP);
        assertThat(job.getValue().getJobClass()).isEqualTo(SiteScanJob.class);
        assertThat(job.getValue().isDurable()).isTrue();
        assertThat(job.getValue().getJobDataMap().getString(SiteScanJob.SITE_PATH)).isEqualTo("/sites/acme");
        CronTrigger cron = (CronTrigger) trigger.getValue();
        assertThat(cron.getName()).isEqualTo(NAME);
        assertThat(cron.getJobName()).isEqualTo(NAME);
        assertThat(cron.getJobGroup()).isEqualTo(GROUP);
        assertThat(cron.getCronExpression()).isEqualTo("0 0 3 * * ?");
        // A missed window is not caught up: the next run reads the same site, only fresher.
        assertThat(cron.getMisfireInstruction()).isEqualTo(CronTrigger.MISFIRE_INSTRUCTION_DO_NOTHING);
    }

    @Test
    void aFirstScheduleRemovesNothing() throws Exception {
        ScanScheduler.schedule("/sites/acme", "en", "0 0 3 * * ?", new JobDataMap());

        verify(quartz, never()).unscheduleJob(anyString(), anyString());
        verify(quartz, never()).deleteJob(anyString(), anyString());
        verify(quartz).scheduleJob(any(Trigger.class));
    }

    @Test
    void scheduleFailsWhenJahiaHasNoScheduler() {
        // The servlet answers 500 and the editor saves again; a schedule must not look saved when it is not.
        spring.when(() -> SpringContextSingleton.getBean("SchedulerService")).thenReturn(null);

        assertThatThrownBy(() -> ScanScheduler.schedule("/sites/acme", "en", "0 0 3 * * ?", new JobDataMap()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void scheduleFailsOnAnExpressionQuartzRefuses() throws SchedulerException {
        assertThatThrownBy(() -> ScanScheduler.schedule("/sites/acme", "en", "every night", new JobDataMap()))
                .isInstanceOf(Exception.class);
        verify(quartz, never()).addJob(any(), org.mockito.ArgumentMatchers.anyBoolean());
        verify(quartz, never()).scheduleJob(any(Trigger.class));
    }

    @Test
    void unscheduleRemovesTheTriggerAndTheJobOfThatSiteOnly() throws Exception {
        when(quartz.getTrigger(NAME, GROUP)).thenReturn(mock(Trigger.class));
        when(quartz.getJobDetail(NAME, GROUP)).thenReturn(mock(JobDetail.class));

        ScanScheduler.unschedule("/sites/acme", "en");

        verify(quartz).unscheduleJob(NAME, GROUP);
        verify(quartz).deleteJob(NAME, GROUP);
    }

    @Test
    void unscheduleNeverFails() throws Exception {
        when(quartz.getTrigger(NAME, GROUP)).thenThrow(new SchedulerException("store down"));

        ScanScheduler.unschedule("/sites/acme", "en");

        spring.when(() -> SpringContextSingleton.getBean("SchedulerService")).thenReturn("not a scheduler");
        ScanScheduler.unschedule("/sites/acme", "en");
        verify(quartz, never()).deleteJob(anyString(), anyString());
    }

    @Test
    void theNextRunIsTheNextFireTimeOfTheTrigger() throws Exception {
        Trigger trigger = mock(Trigger.class);
        Date next = new Date(1_800_000_000_000L);
        when(trigger.getNextFireTime()).thenReturn(next);
        when(quartz.getTrigger(NAME, GROUP)).thenReturn(trigger);

        assertThat(ScanScheduler.nextRun("/sites/acme", "en")).isEqualTo(next);
    }

    @Test
    void thereIsNoNextRunWithoutATriggerOrAScheduler() throws Exception {
        assertThat(ScanScheduler.nextRun("/sites/acme", "en")).isNull();

        when(quartz.getTrigger(NAME, GROUP)).thenThrow(new SchedulerException("store down"));
        assertThat(ScanScheduler.nextRun("/sites/acme", "en")).isNull();
    }

    @Test
    void unscheduleAllRemovesEveryTriggerAndJobOfTheModuleOnly() throws Exception {
        when(quartz.getTriggerNames(GROUP)).thenReturn(new String[] {NAME, "geoScan:_sites_beta:fr"});
        when(quartz.getJobNames(GROUP)).thenReturn(new String[] {NAME, "geoScan:_sites_beta:fr"});

        ScanScheduler.unscheduleAll();

        verify(quartz).unscheduleJob(NAME, GROUP);
        verify(quartz).unscheduleJob("geoScan:_sites_beta:fr", GROUP);
        verify(quartz).deleteJob(NAME, GROUP);
        verify(quartz).deleteJob("geoScan:_sites_beta:fr", GROUP);
        verify(quartz, never()).getTriggerNames(org.mockito.ArgumentMatchers.argThat(g -> !GROUP.equals(g)));
    }

    @Test
    void unscheduleAllNeverFails() throws Exception {
        when(quartz.getTriggerNames(GROUP)).thenThrow(new SchedulerException("store down"));

        ScanScheduler.unscheduleAll();

        verify(quartz, never()).deleteJob(anyString(), anyString());
    }
}
