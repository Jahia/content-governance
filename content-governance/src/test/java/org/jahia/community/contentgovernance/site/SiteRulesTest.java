package org.jahia.community.contentgovernance.site;

import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRPropertyWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.jcr.RepositoryException;
import java.time.Instant;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The last run of the site rules, which the Site quality screen reads from the private node of the module: always
 * with a system session, since the node does not inherit the permissions of the site.
 */
class SiteRulesTest {

    private static final Instant RAN_AT = Instant.parse("2026-11-30T08:15:00Z");

    private MockedStatic<JCRTemplate> templates;
    private JCRTemplate template;
    private JCRSessionWrapper session;
    private JCRNodeWrapper site;
    private JCRNodeWrapper store;

    @BeforeEach
    void openTheSystemSession() throws RepositoryException {
        session = mock(JCRSessionWrapper.class);
        template = mock(JCRTemplate.class);
        templates = mockStatic(JCRTemplate.class);
        templates.when(JCRTemplate::getInstance).thenReturn(template);
        when(template.doExecuteWithSystemSessionAsUser(isNull(), eq("default"), isNull(), any()))
                .thenAnswer(call -> call.<JCRCallback<?>>getArgument(3).doInJCR(session));
        site = mock(JCRNodeWrapper.class);
        store = mock(JCRNodeWrapper.class);
        when(session.nodeExists("/sites/acme")).thenReturn(true);
        when(session.getNode("/sites/acme")).thenReturn(site);
        when(site.hasNode("content-governance")).thenReturn(true);
        when(site.getNode("content-governance")).thenReturn(store);
    }

    @AfterEach
    void closeTemplates() {
        templates.close();
    }

    /** Stores a run with these properties, as {@code SiteRules.run} writes it. */
    private void stored(Map<String, Object> properties) throws RepositoryException {
        JCRNodeWrapper run = mock(JCRNodeWrapper.class);
        when(store.hasNode(SiteRules.NODE)).thenReturn(true);
        when(store.getNode(SiteRules.NODE)).thenReturn(run);
        for (Map.Entry<String, Object> property : properties.entrySet()) {
            JCRPropertyWrapper value = mock(JCRPropertyWrapper.class);
            if (property.getValue() instanceof Instant instant) {
                Calendar calendar = Calendar.getInstance();
                calendar.setTimeInMillis(instant.toEpochMilli());
                when(value.getDate()).thenReturn(calendar);
            } else {
                when(value.getString()).thenReturn((String) property.getValue());
            }
            when(run.hasProperty(property.getKey())).thenReturn(true);
            when(run.getProperty(property.getKey())).thenReturn(value);
        }
    }

    @Test
    @DisplayName("the last run is read back with its time and its results, through a system session of the edit workspace")
    void last_readsTheStoredRun() throws Exception {
        List<CheckResult> results = List.of(new CheckResult("geo.llmsPresent", false, Map.of("status", 404),
                List.of(new Finding("geo.llmsPresent", "minor", "404", "https://www.acme.com/llms.txt"))));
        stored(Map.of("ranAt", RAN_AT, "results", SiteRunJson.write(results)));

        SiteRun run = new SiteRules().last("acme");

        assertThat(run).isEqualTo(new SiteRun(RAN_AT, results));
        verify(template).doExecuteWithSystemSessionAsUser(isNull(), eq("default"), isNull(), any());
    }

    @Test
    @DisplayName("a site where the site rules never ran has no last run")
    void last_neverRan_isNull() throws RepositoryException {
        assertThat(new SiteRules().last("acme")).isNull();

        when(site.hasNode("content-governance")).thenReturn(false);
        assertThat(new SiteRules().last("acme")).isNull();

        when(session.nodeExists("/sites/gone")).thenReturn(false);
        assertThat(new SiteRules().last("gone")).isNull();
    }

    @Test
    @DisplayName("a run that lacks its time or its results, or whose results cannot be read, is no run")
    void last_partialOrUnreadableRun_isNull() throws RepositoryException {
        stored(Map.of("results", "[]"));
        assertThat(new SiteRules().last("acme")).isNull();

        stored(Map.of("ranAt", RAN_AT));
        assertThat(new SiteRules().last("acme")).isNull();

        stored(Map.of("ranAt", RAN_AT, "results", "{not json"));
        assertThat(new SiteRules().last("acme")).isNull();
    }

    @Test
    @DisplayName("a run with no results is an empty list, never null")
    void siteRun_withNoResults_isEmpty() {
        assertThat(new SiteRun(RAN_AT, null).results()).isEmpty();
    }
}
