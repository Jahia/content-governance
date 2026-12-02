package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.audit.graphql.GqlAuditRun;
import org.jahia.community.contentgovernance.audit.model.AuditRun;
import org.jahia.community.contentgovernance.audit.model.AuditSummary;
import org.jahia.community.contentgovernance.audit.service.spi.AuditHistoryService;
import org.jahia.community.contentgovernance.check.CheckRegistry;
import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.check.spi.ContentCheck;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.html.rules.Scope;
import org.jahia.community.contentgovernance.rules.ContentRule;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.settings.DrawerDisplay;
import org.jahia.community.contentgovernance.site.SiteRules;
import org.jahia.community.contentgovernance.site.SiteRun;
import org.jahia.modules.graphql.provider.dxm.DataFetchingException;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.jcr.RepositoryException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GqlContentGovernanceTest {

    private static final String HOME = "/sites/digitall/home";

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "/sites/digitall, digitall",
        "/sites/digitall/home, digitall",
        "/sites/digitall/home/main/intro, digitall",
        "/sites/digitall/home/release..notes, digitall",
        "/sites/digitall/home/v1../intro, digitall"
    })
    @DisplayName("a path under a site names that site")
    void siteOf_readsTheSiteOfThePath(String path, String siteKey) {
        assertThat(GqlContentGovernance.siteOf(path)).isEqualTo(siteKey);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/sites/a/../b/home", "/sites/a/home/../../b/home", "/sites/a/..", "/sites/..", "/sites/",
        "/sites", "/", "", "/content/home", "sites/a/home"})
    @DisplayName("a path that climbs with .., or that is not under a site, is refused before the gate of a site")
    void siteOf_refusesAPathOutOfItsSite(String path) {
        assertThatThrownBy(() -> GqlContentGovernance.siteOf(path))
                .isInstanceOf(DataFetchingException.class)
                .hasMessage(GqlContentGovernance.INVALID_PATH);
    }

    /** The fields, called as a client calls them: the services of the module are mocks, the gate is the real one. */
    @Nested
    @ExtendWith(MockitoExtension.class)
    class Fields {

        @Mock
        private AuditHistoryService audits;
        @Mock
        private CheckRegistry checks;
        @Mock
        private HtmlCheck pages;
        @Mock
        private DrawerDisplay display;
        @Mock
        private SiteRules siteRules;
        @InjectMocks
        private GqlContentGovernance query;

        private Caller caller;
        private JCRSiteNode digitall;

        @BeforeEach
        void signIn() {
            caller = Caller.signedIn("jane");
            digitall = caller.site("digitall", "en", "fr");
        }

        @AfterEach
        void signOut() {
            caller.close();
        }

        @Test
        @DisplayName("drawerDisplay gives each element that the cfg of the server shows, to any signed-in user")
        void drawerDisplay_givesTheElementsOfTheCfg() {
            when(display.shown()).thenReturn(new DrawerDisplay.Shown(true, false, true));

            GqlDrawerDisplay shown = query.drawerDisplay();

            assertThat(shown.isFixFirst()).isTrue();
            assertThat(shown.isPreviewButton()).isFalse();
            assertThat(shown.isPageSummary()).isTrue();
        }

        @Test
        @DisplayName("drawerDisplay refuses the guest without reading the cfg")
        void drawerDisplay_refusesTheGuest() {
            caller.close();
            caller = Caller.guest();

            assertThatThrownBy(query::drawerDisplay).hasMessage(SiteAccess.DENIED);
            verifyNoInteractions(display);
        }

        @Test
        @DisplayName("siteSettings refuses a site that the caller cannot read, as the guest")
        void siteSettings_refusesASiteThatTheCallerCannotRead() {
            assertThatThrownBy(() -> query.siteSettings("intranet")).hasMessage(SiteAccess.DENIED);
            assertThat(query.siteSettings("digitall").getSiteKey()).isEqualTo("digitall");
        }

        @Test
        @DisplayName("contentRules refuses a malformed language before it reads the site")
        void contentRules_refusesAMalformedLanguage() throws RepositoryException {
            assertThatThrownBy(() -> query.contentRules("digitall", "fr'; DROP")).hasMessage("Invalid language");
            assertThatThrownBy(() -> query.contentRules("digitall", "f")).hasMessage("Invalid language");
            verify(caller.session(), never()).getNode(anyString());
        }

        @Test
        @DisplayName("contentRules refuses a site that the caller cannot read")
        void contentRules_refusesASiteThatTheCallerCannotRead() {
            assertThatThrownBy(() -> query.contentRules("intranet", null)).hasMessage(SiteAccess.DENIED);
            verifyNoInteractions(checks);
        }

        @Test
        @DisplayName("contentRules gives every rule of the site in the language of the call, with the status of its check")
        void contentRules_givesTheRulesOfTheSite() {
            when(checks.status(any())).thenReturn(new CheckRegistry.Status(true, null, null));
            when(checks.blocking(any())).thenAnswer(invocation -> "seo.title".equals(
                    invocation.<ContentRule>getArgument(0).id()));
            when(checks.siteRule(any())).thenAnswer(invocation -> "geo.llmsPresent".equals(
                    invocation.<ContentRule>getArgument(0).id()));

            List<GqlContentRule> rules = query.contentRules("digitall", "fr");

            assertThat(rules).extracting(GqlContentRule::getId)
                    .containsExactlyElementsOf(ContentRules.base().all().stream().map(ContentRule::id).toList());
            GqlContentRule title = rules.stream().filter(rule -> "seo.title".equals(rule.getId())).findFirst().orElseThrow();
            assertThat(title.getLabel()).isEqualTo("Longueur du titre");
            assertThat(title.isBlocking()).isTrue();
            assertThat(title.isSiteRule()).isFalse();
            assertThat(title.isSwitchedOn()).isTrue();
            assertThat(title.isNew()).isFalse();
            assertThat(rules.stream().filter(GqlContentRule::isSiteRule).map(GqlContentRule::getId))
                    .containsExactly("geo.llmsPresent");
        }

        @Test
        @DisplayName("contentRules gives the switch of a rule that the layout of the site switches off")
        void contentRules_givesTheSwitchOfTheLayout() {
            caller.layout("digitall", "{\"off\":[\"seo.title\"]}");
            when(checks.status(any())).thenReturn(new CheckRegistry.Status(true, null, null));

            GqlContentRule title = query.contentRules("digitall", null).stream()
                    .filter(rule -> "seo.title".equals(rule.getId())).findFirst().orElseThrow();

            assertThat(title.isSwitchedOn()).isFalse();
            assertThat(title.isEnabled()).isFalse();
            assertThat(title.getLabel()).isEqualTo("Title length");
        }

        @Test
        @DisplayName("siteRuleRun is for whoever may open jContent on a site that enables the module")
        void siteRuleRun_needsJContentAndTheModule() throws RepositoryException {
            assertThatThrownBy(() -> query.siteRuleRun("digitall")).hasMessage(SiteAccess.DENIED);
            JCRSiteNode other = caller.site("other", List.of("another-module"), "en");
            Caller.grant(other, SiteAccess.CONTENT_PERMISSION);
            assertThatThrownBy(() -> query.siteRuleRun("other")).hasMessage(SiteAccess.DENIED);
            verify(siteRules, never()).last(anyString());
        }

        @Test
        @DisplayName("siteRuleRun gives the last run of the site, or null when the site rules never ran there")
        void siteRuleRun_givesTheLastRun() throws RepositoryException {
            Caller.grant(digitall, SiteAccess.CONTENT_PERMISSION);
            Instant ranAt = Instant.parse("2026-12-02T09:30:00Z");
            when(siteRules.last("digitall")).thenReturn(null,
                    new SiteRun(ranAt, List.of(new CheckResult("geo.llmsPresent", false, Map.of(), List.of()))));

            assertThat(query.siteRuleRun("digitall")).isNull();
            GqlSiteRuleRun run = query.siteRuleRun("digitall");
            assertThat(run.getRanAt()).isEqualTo("2026-12-02T09:30:00Z");
            assertThat(run.getResults()).extracting(GqlCheckResult::getRuleId, GqlCheckResult::getPassed)
                    .containsExactly(tuple("geo.llmsPresent", false));
        }

        @Test
        @DisplayName("siteRuleRun says when the store of the site rules could not be read")
        void siteRuleRun_reportsAFailureOfTheStore() throws RepositoryException {
            Caller.grant(digitall, SiteAccess.CONTENT_PERMISSION);
            when(siteRules.last("digitall")).thenThrow(new RepositoryException("down"));

            assertThatThrownBy(() -> query.siteRuleRun("digitall")).hasMessage("The site rules could not be read");
        }

        @Test
        @DisplayName("contentDomains refuses a malformed language and a site that the caller cannot read")
        void contentDomains_refusesBadInput() {
            assertThatThrownBy(() -> query.contentDomains("digitall", "<script>", null)).hasMessage("Invalid language");
            assertThatThrownBy(() -> query.contentDomains("intranet", null, null)).hasMessage(SiteAccess.DENIED);
        }

        @Test
        @DisplayName("contentDomains lists the domains that are on, and those that are off too with includeOff")
        void contentDomains_listsTheDomainsThatAreOnOrAll() {
            caller.layout("digitall", "{\"off\":[\"compliance\"]}");

            List<GqlContentDomain> on = query.contentDomains("digitall", "fr", null);
            List<GqlContentDomain> all = query.contentDomains("digitall", "fr", true);

            assertThat(on).extracting(GqlContentDomain::getId).containsExactly("quality", "geo");
            assertThat(on.get(0).getLabel()).isEqualTo("Qualité de la page");
            assertThat(query.contentDomains("digitall", null, false)).extracting(GqlContentDomain::getId)
                    .containsExactly("quality", "geo");
            assertThat(all).extracting(GqlContentDomain::getId, GqlContentDomain::isOn)
                    .containsExactly(tuple("quality", true),
                            tuple("geo", true),
                            tuple("compliance", false));
        }

        @Test
        @DisplayName("siteLayout gives the layout that the site saved, and none for a site that keeps the default")
        void siteLayout_givesTheSavedLayout() {
            caller.site("intranet", "en");
            caller.layout("digitall", "{\"off\":[\"geo.citations\"]}");

            GqlSiteLayout saved = query.siteLayout("digitall");
            GqlSiteLayout none = query.siteLayout("intranet");

            assertThat(saved.isSaved()).isTrue();
            assertThat(saved.getOff()).containsExactly("geo.citations");
            assertThat(saved.getJson()).contains("geo.citations");
            assertThat(none.isSaved()).isFalse();
            assertThat(none.getJson()).isNull();
            assertThat(none.getOff()).isEmpty();
            assertThatThrownBy(() -> query.siteLayout("missing")).hasMessage(SiteAccess.DENIED);
        }

        @Test
        @DisplayName("checkText checks its input before the site: the language, the length of the text and the scope")
        void checkText_checksItsInput() {
            String longest = "a".repeat(GqlContentGovernance.MAX_TEXT);

            assertThatThrownBy(() -> query.checkText(HOME, "english", "Hello", null)).hasMessage("Invalid language");
            assertThatThrownBy(() -> query.checkText(HOME, "en", longest + "a", null))
                    .hasMessage("The text is longer than 200000 characters");
            assertThatThrownBy(() -> query.checkText(HOME, "en", "Hello", "SITE")).hasMessage("The scope is VALUE or PAGE");
            assertThatThrownBy(() -> query.checkText(HOME, "en", "Hello", "value")).hasMessage("The scope is VALUE or PAGE");
            assertThatThrownBy(() -> query.checkText("/sites/other/../digitall/home", "en", "Hello", null))
                    .hasMessage(GqlContentGovernance.INVALID_PATH);
            verifyNoInteractions(checks);
        }

        @Test
        @DisplayName("checkText refuses a path that the caller cannot read, on a site they can read")
        void checkText_refusesAPathThatTheCallerCannotRead() throws RepositoryException {
            assertThatThrownBy(() -> query.checkText(HOME, "en", "Hello", null)).hasMessage(SiteAccess.DENIED);
            assertThatThrownBy(() -> query.checkText("/sites/intranet/home", "en", "Hello", null))
                    .hasMessage(SiteAccess.DENIED);
            when(caller.session().nodeExists(HOME)).thenThrow(new RepositoryException("down"));
            assertThatThrownBy(() -> query.checkText(HOME, "en", "Hello", null)).hasMessage("The path could not be read");
            verifyNoInteractions(checks);
        }

        @Test
        @DisplayName("checkText runs the checks of the scope on the text, and gives each finding with its values")
        void checkText_givesTheFindings() {
            caller.read(HOME, mock(JCRNodeWrapper.class));
            ArgumentCaptor<CheckInput> input = ArgumentCaptor.forClass(CheckInput.class);
            Finding finding = new Finding("compliance.click-here", "minor", "click here", "Now click here",
                    null, Map.of("start", 4), "8f1c", "text");
            ContentRule rule = ContentRules.base().get("seo.title");
            when(checks.run(input.capture(), eq(Set.of())))
                    .thenReturn(List.of(new CheckRegistry.Checked(rule, finding)));

            List<GqlCheckFinding> value = query.checkText(HOME, "en", "Now click here", null);
            query.checkText(HOME, "en", "Now click here", "VALUE");
            query.checkText(HOME, "en", "<html><title>Home</title></html>", "PAGE");

            assertThat(value).hasSize(1);
            assertThat(value.get(0).getRuleId()).isEqualTo("compliance.click-here");
            assertThat(value.get(0).getText()).isEqualTo("click here");
            assertThat(value.get(0).getValues()).isEqualTo("{\"start\":4}");
            assertThat(input.getAllValues()).extracting(CheckInput::scope)
                    .containsExactly(ContentCheck.Scope.VALUE, ContentCheck.Scope.VALUE, ContentCheck.Scope.PAGE);
            assertThat(input.getAllValues()).extracting(CheckInput::path).containsOnly(HOME);
        }

        @Test
        @DisplayName("checkPage refuses a malformed language and a path out of its site before any render")
        void checkPage_checksItsInput() throws RepositoryException {
            assertThatThrownBy(() -> query.checkPage(HOME, "en us")).hasMessage("Invalid language");
            assertThatThrownBy(() -> query.checkPage("/sites/digitall/../intranet", "en"))
                    .hasMessage(GqlContentGovernance.INVALID_PATH);
            assertThatThrownBy(() -> query.checkPage("/sites/intranet/home", "en")).hasMessage(SiteAccess.DENIED);
            verify(pages, never()).render(any(), anyString());
        }

        @Test
        @DisplayName("checkPage renders the page as the caller in the language, and gives the result of each rule")
        void checkPage_givesTheResults() throws RepositoryException {
            HtmlCheck.Rendered rendered = new HtmlCheck.Rendered(HOME, "jnt:page", Scope.PAGE, Jsoup.parse("<p>Hi</p>"),
                    Set.of(), Map.of());
            when(pages.render(caller.session(), HOME)).thenReturn(rendered);
            when(pages.results(rendered, Locale.FRENCH)).thenReturn(List.of(
                    new CheckResult("seo.title", true, Map.of("length", 42), List.of())));

            GqlPageCheck check = query.checkPage(HOME, "fr");

            assertThat(check.getPath()).isEqualTo(HOME);
            assertThat(check.getResults()).extracting(GqlCheckResult::getRuleId).containsExactly("seo.title");
            assertThat(check.getResults().get(0).getValues()).isEqualTo("{\"length\":42}");
            verify(caller.factory()).getCurrentUserSession("default", Locale.FRENCH);
        }

        @Test
        @DisplayName("checkPage answers a page that the caller cannot read as denied, and names a page Jahia could not render")
        void checkPage_answersEachOutcome() throws RepositoryException {
            when(pages.render(caller.session(), HOME)).thenReturn(new HtmlCheck.NotFound(HOME),
                    new HtmlCheck.RenderFailed(HOME, "no template"));

            assertThatThrownBy(() -> query.checkPage(HOME, "en")).hasMessage(SiteAccess.DENIED);
            assertThatThrownBy(() -> query.checkPage(HOME, "en")).hasMessage("Jahia could not render " + HOME);
            doThrow(new RepositoryException("down")).when(pages).render(caller.session(), HOME);
            assertThatThrownBy(() -> query.checkPage(HOME, "en")).hasMessage("The path could not be read");
        }

        @Test
        @DisplayName("pageAudits reads the runs of Page quality when the tab is omitted, and of the tab it names otherwise")
        void pageAudits_readsTheTabOfPageQualityByDefault() throws RepositoryException {
            Caller.grant(digitall, SiteAccess.CONTENT_PERMISSION);
            caller.page(digitall, HOME);
            when(audits.history("/sites/digitall", "id:" + HOME, "en", AuditHistoryService.AUDIT_TAB))
                    .thenReturn(List.of(new AuditRun("audit", 0L, "jane", new AuditSummary(Map.of(), 0, -1), null)));

            assertThat(query.pageAudits(HOME, "en", null, null)).extracting(GqlAuditRun::getTab).containsExactly("audit");
            assertThat(query.pageAudits(HOME, "en", "geo", null)).isEmpty();
            verify(audits).history("/sites/digitall", "id:" + HOME, "en", "geo");
        }

        @Test
        @DisplayName("manualRuns reads the runs of the rules on demand of a subdomain under its own tab")
        void manualRuns_readsTheTabOfTheSubdomain() throws RepositoryException {
            Caller.grant(digitall, SiteAccess.CONTENT_PERMISSION);
            caller.page(digitall, HOME);

            assertThat(query.manualRuns(HOME, "en", "writing", null)).isEmpty();
            verify(audits).history("/sites/digitall", "id:" + HOME, "en", "manual:writing");
        }

        @Test
        @DisplayName("siteAudits refuses a caller who may not open jContent on the site")
        void siteAudits_needsJContentAccess() {
            assertThatThrownBy(() -> query.siteAudits("digitall", "en", null)).hasMessage(SiteAccess.DENIED);
            verifyNoInteractions(audits);
        }
    }
}
