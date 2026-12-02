package org.jahia.community.contentgovernance.audit.graphql;

import graphql.GraphQLContext;
import graphql.schema.DataFetchingEnvironment;
import org.jahia.community.contentgovernance.audit.model.AuditRun;
import org.jahia.community.contentgovernance.audit.model.AuditSummary;
import org.jahia.community.contentgovernance.audit.service.spi.AuditHistoryService;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.graphql.Caller;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.html.rules.Scope;
import org.jahia.community.contentgovernance.rules.ContentRule;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.rules.SiteCatalogs;
import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.jcr.RepositoryException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The rules on demand of a subdomain ({@code trigger: manual}): the access first, then the rules of the server on the
 * page rendered as the caller, with the results that the drawer of the caller measured for the rules of the browser.
 * The module acme-rules ships them, in the subdomains writing and terms of Content Governance.
 */
@ExtendWith(MockitoExtension.class)
class ManualRunsTest {

    private static final String HOME = "/sites/digitall/home";
    private static final String HOME_ID = "id:" + HOME;
    private static final String MODULE = "acme-rules";

    @TempDir
    static Path folder;

    @Mock
    private AuditHistoryService service;
    @Mock
    private HtmlCheck pages;

    private AutoCloseable acme;
    private Caller caller;
    private HtmlCheck.Rendered rendered;

    private static void rule(String id, String values) throws IOException {
        Files.writeString(folder.resolve(id + ".md"), "---\ncheckType: CODE\nevaluator: " + id + "\n" + values
                + "---\nWhat the rule asks.\n");
    }

    @BeforeEach
    void startAcme() throws IOException {
        rule("acme.tone", "subdomain: writing\nseverity: moderate\ntrigger: manual\n");
        rule("acme.alt", "subdomain: writing\nseverity: minor\ntrigger: manual\nruntime: browser\n");
        rule("acme.off", "subdomain: writing\nseverity: minor\ntrigger: manual\nenabled: false\n");
        rule("acme.auto", "subdomain: writing\nseverity: minor\n");
        rule("acme.lost", "subdomain: acme.nowhere\nseverity: minor\ntrigger: manual\n");
        rule("acme.glossary", "subdomain: terms\nseverity: serious\ntrigger: manual\nruntime: browser\n");
        acme = SiteCatalogs.ship(MODULE, folder);
        caller = Caller.signedIn("jane");
        JCRSiteNode digitall = caller.site("digitall", List.of(SiteFeatures.MODULE, MODULE), "en", "fr");
        Caller.grant(digitall, AuditAccess.SITE_PERMISSION);
        caller.page(digitall, HOME);
        rendered = new HtmlCheck.Rendered(HOME, "jnt:page", Scope.PAGE, Jsoup.parse("<p>Hey</p>"), Set.of(), Map.of());
    }

    @AfterEach
    void stopAcme() throws Exception {
        caller.close();
        acme.close();
    }

    private static AuditRun stored(String subdomain) {
        return new AuditRun(AuditHistoryService.manualTab(subdomain), 0L, "jane",
                new AuditSummary(Map.of(), 0, -1), "{\"results\":[]}");
    }

    private static DataFetchingEnvironment request() {
        DataFetchingEnvironment environment = mock(DataFetchingEnvironment.class);
        when(environment.getGraphQlContext()).thenReturn(GraphQLContext.newContext().build());
        return environment;
    }

    @Test
    @DisplayName("the rules on demand of a subdomain are those that are on and placed in it, in the order of the rules")
    void manualRules_keepsTheRulesOnDemandThatRun() {
        ContentRules rules = ContentRules.forSite("digitall");

        assertThat(ManualRuns.manualRules(rules, "writing")).extracting(ContentRule::id)
                .containsExactly("acme.alt", "acme.tone");
        assertThat(ManualRuns.manualRules(rules, "acme.nowhere")).as("a subdomain that no module declares").isEmpty();
        assertThat(ManualRuns.manualRules(rules, "seo")).isEmpty();
    }

    @Test
    @DisplayName("a run renders the page as the caller for the rules of the server, adds the results of the browser and stores both")
    void run_storesTheResultsOfTheServerAndOfTheBrowser() throws RepositoryException {
        when(pages.render(caller.session(), HOME)).thenReturn(rendered);
        when(pages.manualResults(rendered, Locale.FRENCH, Set.of("acme.tone")))
                .thenReturn(List.of(new CheckResult("acme.tone", false, Map.of("score", 40), List.of())));
        ArgumentCaptor<JSONObject> results = ArgumentCaptor.forClass(JSONObject.class);
        when(service.saveManualRun(eq("/sites/digitall"), eq(HOME_ID), eq("fr"), eq("writing"), eq("jane"),
                results.capture())).thenReturn(stored("writing"));
        String browser = new JSONArray()
                .put(new JSONObject().put("ruleId", "acme.alt").put("passed", true))
                .put(new JSONObject().put("ruleId", "seo.title").put("passed", false))
                .toString();

        GqlAuditRun run = ManualRuns.run(service, pages, HOME, "fr", "writing", browser, request());

        assertThat(run.getTab()).isEqualTo("manual:writing");
        JSONArray sent = results.getValue().getJSONArray("results");
        assertThat(sent.length()).as("a result of the browser for a rule of another subdomain is dropped").isEqualTo(2);
        assertThat(sent.getJSONObject(0).getString("ruleId")).isEqualTo("acme.tone");
        assertThat(sent.getJSONObject(1).getString("ruleId")).isEqualTo("acme.alt");
        verify(caller.factory()).getCurrentUserSession("default", Locale.FRENCH);
    }

    @Test
    @DisplayName("a subdomain whose rules on demand all run in the browser renders nothing")
    void run_withRulesOfTheBrowserOnly() throws RepositoryException {
        when(service.saveManualRun(anyString(), anyString(), anyString(), eq("terms"), anyString(), any()))
                .thenReturn(stored("terms"));

        ManualRuns.run(service, pages, HOME, "en", "terms", null, null);

        verifyNoInteractions(pages);
    }

    @Test
    @DisplayName("a subdomain with no rule on demand is refused before any render")
    void run_refusesASubdomainWithNoRuleOnDemand() {
        assertThatThrownBy(() -> ManualRuns.run(service, pages, HOME, "en", "seo", null, null))
                .hasMessage("The subdomain seo has no rule that runs on demand");
        verifyNoInteractions(pages, service);
    }

    @Test
    @DisplayName("a caller without access, or a subdomain that the site switches off, is refused before the rules are read")
    void run_checksTheAccessFirst() {
        assertThatThrownBy(() -> ManualRuns.run(service, pages, "/sites/digitall/secret", "en", "writing", null, null))
                .hasMessage(AuditAccess.DENIED);
        caller.layout("digitall", "{\"off\":[\"writing\"]}");
        assertThatThrownBy(() -> ManualRuns.run(service, pages, HOME, "en", "writing", null, null))
                .hasMessage(AuditAccess.DENIED);
        caller.close();
        caller = Caller.guest();
        assertThatThrownBy(() -> ManualRuns.run(service, pages, HOME, "en", "writing", null, null))
                .hasMessage(AuditAccess.DENIED);
        verifyNoInteractions(pages, service);
    }

    @Test
    @DisplayName("a page that Jahia could not render is named, and a failure to read it is said")
    void run_reportsAPageThatCouldNotRender() throws RepositoryException {
        when(pages.render(caller.session(), HOME)).thenReturn(new HtmlCheck.RenderFailed(HOME, "no template"),
                new HtmlCheck.NotFound(HOME));

        assertThatThrownBy(() -> ManualRuns.run(service, pages, HOME, "en", "writing", null, null))
                .hasMessage("Jahia could not render " + HOME);
        assertThatThrownBy(() -> ManualRuns.run(service, pages, HOME, "en", "writing", null, null))
                .hasMessage("Jahia could not render " + HOME);
        doThrow(new RepositoryException("down")).when(pages).render(caller.session(), HOME);
        assertThatThrownBy(() -> ManualRuns.run(service, pages, HOME, "en", "writing", null, null))
                .hasMessage("The page could not be read");
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("results of the browser that are not a JSON array are refused, and nothing is stored")
    void run_refusesBrowserResultsThatAreNotAnArray() {
        assertThatThrownBy(() -> ManualRuns.run(service, pages, HOME, "en", "terms", "{}", null))
                .hasMessage("The results are not a JSON array");
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("one run per request, and a failure of the store is said")
    void run_once() throws RepositoryException {
        when(service.saveManualRun(anyString(), anyString(), anyString(), anyString(), anyString(), any()))
                .thenThrow(new RepositoryException("down"));
        DataFetchingEnvironment request = request();

        assertThatThrownBy(() -> ManualRuns.run(service, pages, HOME, "en", "terms", null, request))
                .hasMessage("The run could not be stored");
        assertThatThrownBy(() -> ManualRuns.run(service, pages, HOME, "en", "terms", null, request))
                .hasMessage("Too many runManualRules in one request");
    }

    @Test
    @DisplayName("history reads the runs of the subdomain under its own tab, 20 times at most per request")
    void history_readsTheTabOfTheSubdomain() throws RepositoryException {
        when(service.history("/sites/digitall", HOME_ID, "en", "manual:writing")).thenReturn(List.of(stored("writing")));
        DataFetchingEnvironment request = request();

        assertThat(ManualRuns.history(service, HOME, "en", "writing", request)).extracting(GqlAuditRun::getResults)
                .containsExactly("{\"results\":[]}");
        for (int i = 1; i < ManualRuns.MAX_READS_PER_REQUEST; i++) {
            ManualRuns.history(service, HOME, "en", "writing", request);
        }
        assertThatThrownBy(() -> ManualRuns.history(service, HOME, "en", "writing", request))
                .hasMessage("Too many manualRuns in one request");
    }

    @Test
    @DisplayName("history refuses a malformed subdomain and says when the store fails")
    void history_refusals() throws RepositoryException {
        assertThatThrownBy(() -> ManualRuns.history(service, HOME, "en", "writing/../seo", null))
                .hasMessage(AuditAccess.DENIED);
        verify(service, never()).history(anyString(), anyString(), anyString(), anyString());
        when(service.history(anyString(), anyString(), anyString(), anyString())).thenThrow(new RepositoryException("down"));
        assertThatThrownBy(() -> ManualRuns.history(service, HOME, "en", "writing", null))
                .hasMessage("The runs could not be read");
    }
}
