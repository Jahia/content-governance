package org.jahia.community.contentgovernance.audit.graphql;

import graphql.GraphQLContext;
import graphql.schema.DataFetchingEnvironment;
import org.jahia.community.contentgovernance.graphql.Caller;
import org.jahia.modules.graphql.provider.dxm.DataFetchingException;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.jcr.RepositoryException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Who may read and store the runs of a tab (the invariant "Shared audits are counted and checked on the server"): a
 * signed-in user who may open jContent on the site, on a site that enables the module and keeps the tab on, for a page
 * they can read, in a language of the site. Every refusal gives the same answer, so a caller learns nothing.
 */
class AuditAccessTest {

    private static final String HOME = "/sites/digitall/home";

    private Caller caller;
    private JCRSiteNode digitall;
    private JCRNodeWrapper home;

    @BeforeEach
    void signIn() {
        caller = Caller.signedIn("jane");
        digitall = caller.site("digitall", "en", "fr");
        Caller.grant(digitall, AuditAccess.SITE_PERMISSION);
        home = caller.page(digitall, HOME);
    }

    @AfterEach
    void signOut() {
        caller.close();
    }

    @Test
    @DisplayName("a page that the caller may read gives the page and its site")
    void page_givesThePageAndItsSite() {
        AuditAccess.Target target = AuditAccess.page(HOME, "fr", "audit");

        assertThat(target.page()).isSameAs(home);
        assertThat(target.site()).isSameAs(digitall);
    }

    @Test
    @DisplayName("a main resource is audited as a page is")
    void page_takesAMainResource() throws RepositoryException {
        JCRNodeWrapper article = caller.read("/sites/digitall/contents/news", Caller.lenient(JCRNodeWrapper.class));
        when(article.isNodeType("jmix:mainResource")).thenReturn(true);
        when(article.getResolveSite()).thenReturn(digitall);

        assertThat(AuditAccess.page("/sites/digitall/contents/news", "en", "audit").page()).isSameAs(article);
    }

    @Test
    @DisplayName("the guest and a request with no user are refused")
    void page_refusesTheGuest() {
        caller.close();
        caller = Caller.guest();
        caller.page(caller.site("digitall", "en"), HOME);
        assertThatThrownBy(() -> AuditAccess.page(HOME, "en", "audit")).isInstanceOf(DataFetchingException.class)
                .hasMessage(AuditAccess.DENIED);
        assertThatThrownBy(AuditAccess::user).hasMessage(AuditAccess.DENIED);
        caller.close();
        caller = Caller.nobody();
        assertThatThrownBy(AuditAccess::user).hasMessage(AuditAccess.DENIED);
    }

    @Test
    @DisplayName("user gives the name of a signed-in caller, which the store keeps as the author of a run")
    void user_givesTheNameOfTheCaller() {
        assertThat(AuditAccess.user()).isEqualTo("jane");
    }

    @ParameterizedTest(name = "{0} in {1} for {2}")
    @CsvSource(nullValues = "null", value = {
        "null, en, audit",
        "/content/home, en, audit",
        "sites/digitall/home, en, audit",
        "/sites/intranet/../digitall/home, en, audit",
        "/sites/digitall/home, null, audit",
        "/sites/digitall/home, english, audit",
        "/sites/digitall/home, en, null",
        "/sites/digitall/home, en, geo.citations",
        "/sites/digitall/home, en, 9tab"
    })
    @DisplayName("a malformed path, language or tab is refused before the session of the caller reads anything")
    void page_refusesMalformedInputBeforeAnyRead(String path, String language, String tab) throws RepositoryException {
        assertThatThrownBy(() -> AuditAccess.page(path, language, tab)).hasMessage(AuditAccess.DENIED);
        verify(caller.session(), never()).getNode(anyString());
    }

    @Test
    @DisplayName("a subdomain page takes the id of a subdomain, which has a dot, where a tab has none")
    void subdomainPage_takesASubdomain() {
        assertThat(AuditAccess.subdomainPage(HOME, "en", "geo.citations").page()).isSameAs(home);
        assertThatThrownBy(() -> AuditAccess.subdomainPage(HOME, "en", "geo..citations")).hasMessage(AuditAccess.DENIED);
        assertThatThrownBy(() -> AuditAccess.subdomainPage(HOME, "en", null)).hasMessage(AuditAccess.DENIED);
    }

    @Test
    @DisplayName("a page that the caller cannot read, and a node that is neither a page nor a main resource, are refused")
    void page_refusesWhatIsNotAReadablePage() {
        caller.read("/sites/digitall/contents/banner", Caller.lenient(JCRNodeWrapper.class));

        assertThatThrownBy(() -> AuditAccess.page("/sites/digitall/secret", "en", "audit")).hasMessage(AuditAccess.DENIED);
        assertThatThrownBy(() -> AuditAccess.page("/sites/digitall/contents/banner", "en", "audit"))
                .hasMessage(AuditAccess.DENIED);
    }

    @Test
    @DisplayName("a failure of the repository says that the page could not be read")
    void page_reportsAFailureOfTheRepository() throws RepositoryException {
        doThrow(new RepositoryException("down")).when(caller.session()).getNode(HOME);

        assertThatThrownBy(() -> AuditAccess.page(HOME, "en", "audit")).hasMessage("The page could not be read");
    }

    @Test
    @DisplayName("a page of a site where the caller may not open jContent is refused")
    void page_needsJContentAccessOnTheSite() {
        JCRSiteNode intranet = caller.site("intranet", "en");
        caller.page(intranet, "/sites/intranet/home");

        assertThatThrownBy(() -> AuditAccess.page("/sites/intranet/home", "en", "audit")).hasMessage(AuditAccess.DENIED);
    }

    @Test
    @DisplayName("a language that the site does not have is refused, even a well-formed one")
    void page_needsALanguageOfTheSite() {
        assertThatThrownBy(() -> AuditAccess.page(HOME, "de", "audit")).hasMessage(AuditAccess.DENIED);
    }

    @Test
    @DisplayName("a tab that the site switches off is refused on the server, whatever the drawer shows")
    void page_needsTheTabOnForTheSite() {
        caller.layout("digitall", "{\"off\":[\"quality\"]}");

        assertThatThrownBy(() -> AuditAccess.page(HOME, "en", "audit")).hasMessage(AuditAccess.DENIED);
        assertThat(AuditAccess.page(HOME, "en", "geo").page()).as("a tab that stays on").isSameAs(home);
        assertThatThrownBy(() -> AuditAccess.subdomainPage(HOME, "en", "health")).as("a subdomain of quality")
                .hasMessage(AuditAccess.DENIED);
    }

    @Test
    @DisplayName("a site that does not enable the module is refused")
    void page_needsTheModuleOnTheSite() {
        JCRSiteNode other = caller.site("other", List.of("another-module"), "en");
        Caller.grant(other, AuditAccess.SITE_PERMISSION);
        caller.page(other, "/sites/other/home");

        assertThatThrownBy(() -> AuditAccess.page("/sites/other/home", "en", "audit")).hasMessage(AuditAccess.DENIED);
        assertThatThrownBy(() -> AuditAccess.site("other", "en")).hasMessage(AuditAccess.DENIED);
    }

    @Test
    @DisplayName("site gives a site where the caller may open jContent and that keeps Page quality on")
    void site_givesTheSite() {
        assertThat(AuditAccess.site("digitall", "fr")).isSameAs(digitall);
    }

    @ParameterizedTest(name = "\"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"../digitall", "digitall/home", "digi tall"})
    @DisplayName("site refuses a malformed key before any read")
    void site_refusesAMalformedKey(String siteKey) throws RepositoryException {
        assertThatThrownBy(() -> AuditAccess.site(siteKey, "en")).hasMessage(AuditAccess.DENIED);
        verify(caller.session(), never()).getNode(anyString());
    }

    @Test
    @DisplayName("site refuses a bad language, a missing site, a node that is not a site and a site with Page quality off")
    void site_refusesEachCase() {
        caller.read("/sites/folder", Caller.lenient(JCRNodeWrapper.class));

        assertThatThrownBy(() -> AuditAccess.site("digitall", "e")).hasMessage(AuditAccess.DENIED);
        assertThatThrownBy(() -> AuditAccess.site("digitall", "de")).hasMessage(AuditAccess.DENIED);
        assertThatThrownBy(() -> AuditAccess.site("intranet", "en")).hasMessage(AuditAccess.DENIED);
        assertThatThrownBy(() -> AuditAccess.site("folder", "en")).hasMessage(AuditAccess.DENIED);
        caller.layout("digitall", "{\"off\":[\"governance\"]}");
        assertThatThrownBy(() -> AuditAccess.site("digitall", "en")).hasMessage(AuditAccess.DENIED);
    }

    @Test
    @DisplayName("site says when the repository failed")
    void site_reportsAFailureOfTheRepository() throws RepositoryException {
        doThrow(new RepositoryException("down")).when(caller.session()).getNode("/sites/digitall");

        assertThatThrownBy(() -> AuditAccess.site("digitall", "en")).hasMessage("The site could not be read");
    }

    @Test
    @DisplayName("count lets a field run up to its maximum in one request, each field on its own count")
    void count_boundsTheAliasesOfARequest() {
        DataFetchingEnvironment environment = mock(DataFetchingEnvironment.class);
        when(environment.getGraphQlContext()).thenReturn(GraphQLContext.newContext().build());

        AuditAccess.count(environment, "pageAudits", 2);
        AuditAccess.count(environment, "pageAudits", 2);
        AuditAccess.count(environment, "siteAudits", 1);

        assertThatThrownBy(() -> AuditAccess.count(environment, "pageAudits", 2))
                .hasMessage("Too many pageAudits in one request");
        assertThatThrownBy(() -> AuditAccess.count(environment, "siteAudits", 1))
                .hasMessage("Too many siteAudits in one request");
    }

    @Test
    @DisplayName("count lets a call with no environment or no context through: a call from the server itself")
    void count_withNoContext() {
        DataFetchingEnvironment environment = mock(DataFetchingEnvironment.class);

        assertThatNoException().isThrownBy(() -> {
            AuditAccess.count(null, "saveAudit", 0);
            AuditAccess.count(environment, "saveAudit", 0);
        });
    }
}
