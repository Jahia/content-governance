package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.audit.service.spi.AuditHistoryService;
import org.jahia.community.contentgovernance.check.spi.CheckResult;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.jahia.community.contentgovernance.site.SiteRules;
import org.jahia.community.contentgovernance.site.SiteRun;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRPropertyWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.jcr.AccessDeniedException;
import javax.jcr.RepositoryException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The mutations of the layout and of the site rules, authorised on the server: the screens only hide themselves from
 * a user without site-admin, or without admin on the root for the defaults of the system site.
 */
@ExtendWith(MockitoExtension.class)
class GqlContentGovernanceMutationTest {

    private static final String LAYOUT = "{\"off\":[\"geo.citations\"]}";
    private static final String FOLDER = "/sites/digitall/contents/content-governance";

    @Mock
    private AuditHistoryService audits;
    @Mock
    private HtmlCheck pages;
    @Mock
    private SiteRules siteRules;
    @InjectMocks
    private GqlContentGovernanceMutation mutation;

    private Caller caller;
    private JCRSiteNode digitall;

    @BeforeEach
    void signIn() {
        caller = Caller.signedIn("jane");
        digitall = caller.site("digitall", "en");
    }

    @AfterEach
    void signOut() {
        caller.close();
    }

    @Test
    @DisplayName("runSiteRules is for a site administrator of a site that enables the module, never for the system site")
    void runSiteRules_needsSiteAdminOnASiteThatEnablesTheModule() throws RepositoryException {
        JCRSiteNode system = caller.site("systemsite", "en");
        Caller.grant(system, SiteFeatures.SETTINGS_PERMISSION, GqlContentGovernanceMutation.SERVER_PERMISSION);
        JCRSiteNode other = caller.site("other", List.of("another-module"), "en");
        Caller.grant(other, SiteFeatures.SETTINGS_PERMISSION);
        Caller.grant(digitall, SiteAccess.CONTENT_PERMISSION);

        assertThatThrownBy(() -> mutation.runSiteRules("digitall")).hasMessage(SiteAccess.DENIED);
        assertThatThrownBy(() -> mutation.runSiteRules("systemsite")).hasMessage(SiteAccess.DENIED);
        assertThatThrownBy(() -> mutation.runSiteRules("other")).hasMessage(SiteAccess.DENIED);
        assertThatThrownBy(() -> mutation.runSiteRules("intranet")).hasMessage(SiteAccess.DENIED);
        verify(siteRules, never()).run(anyString(), any());
    }

    @Test
    @DisplayName("runSiteRules runs the site rules with no fact of a scan, and gives the run")
    void runSiteRules_givesTheRun() throws RepositoryException {
        Caller.grant(digitall, SiteFeatures.SETTINGS_PERMISSION);
        when(siteRules.run("digitall", Map.of())).thenReturn(new SiteRun(Instant.parse("2026-12-02T09:30:00Z"),
                List.of(new CheckResult("geo.llmsPresent", true, Map.of(), List.of()))));

        GqlSiteRuleRun run = mutation.runSiteRules("digitall");

        assertThat(run.getRanAt()).isEqualTo("2026-12-02T09:30:00Z");
        assertThat(run.getResults()).extracting(GqlCheckResult::getRuleId).containsExactly("geo.llmsPresent");
    }

    @Test
    @DisplayName("runSiteRules says when the site rules could not be run")
    void runSiteRules_reportsAFailure() throws RepositoryException {
        Caller.grant(digitall, SiteFeatures.SETTINGS_PERMISSION);
        when(siteRules.run("digitall", Map.of())).thenThrow(new RepositoryException("down"));

        assertThatThrownBy(() -> mutation.runSiteRules("digitall")).hasMessage("The site rules could not be run");
    }

    @Test
    @DisplayName("saveSiteLayout refuses a layout that is not one with the reason, before it reads the site")
    void saveSiteLayout_refusesALayoutThatIsNotOne() throws RepositoryException {
        assertThatThrownBy(() -> mutation.saveSiteLayout("digitall", "[1]"))
                .hasMessageStartingWith("The layout is not JSON of the shape {domains, off}");
        assertThatThrownBy(() -> mutation.saveSiteLayout("digitall", "{\"off\":[\"seo\",\"seo\"]}"))
                .hasMessage("The layout names seo twice");
        assertThatThrownBy(() -> mutation.saveSiteLayout("digitall", "{\"off\":[\"../x\"]}"))
                .hasMessage("The layout names ../x, which is not an id");
        verify(caller.session(), never()).getNode(anyString());
    }

    @Test
    @DisplayName("saveSiteLayout refuses a caller without site-admin, and a site that does not enable the module")
    void saveSiteLayout_needsSiteAdminOnASiteThatEnablesTheModule() throws RepositoryException {
        Caller.grant(digitall, SiteAccess.CONTENT_PERMISSION);
        JCRSiteNode other = caller.site("other", List.of("another-module"), "en");
        Caller.grant(other, SiteFeatures.SETTINGS_PERMISSION);

        assertThatThrownBy(() -> mutation.saveSiteLayout("digitall", LAYOUT)).hasMessage(SiteAccess.DENIED);
        assertThatThrownBy(() -> mutation.saveSiteLayout("other", LAYOUT)).hasMessage(SiteAccess.DENIED);
        assertThatThrownBy(() -> mutation.resetSiteLayout("digitall")).hasMessage(SiteAccess.DENIED);
        assertThatThrownBy(() -> mutation.saveSiteLayout("intranet", LAYOUT)).hasMessage(SiteAccess.DENIED);
        verify(caller.session(), never()).save();
    }

    @Test
    @DisplayName("saveSiteLayout writes the layout with the session of the caller, and gives it as stored")
    void saveSiteLayout_writesTheLayoutAsTheCaller() throws RepositoryException {
        Caller.grant(digitall, SiteFeatures.SETTINGS_PERMISSION);
        JCRNodeWrapper contents = caller.read("/sites/digitall/contents", Caller.lenient(JCRNodeWrapper.class));
        JCRNodeWrapper folder = Caller.lenient(JCRNodeWrapper.class);
        when(contents.addNode("content-governance", "jnt:contentFolder")).thenReturn(folder);

        GqlSiteLayout saved = mutation.saveSiteLayout("digitall", LAYOUT);

        assertThat(saved.isSaved()).isTrue();
        assertThat(saved.getOff()).containsExactly("geo.citations");
        verify(folder).addMixin("ccsmix:siteLayout");
        verify(folder).setProperty("layout", saved.getJson());
        verify(caller.session()).save();
    }

    @Test
    @DisplayName("resetSiteLayout removes the layout of the site, which then keeps the layout of the system site")
    void resetSiteLayout_removesTheLayout() throws RepositoryException {
        Caller.grant(digitall, SiteFeatures.SETTINGS_PERMISSION);
        JCRNodeWrapper folder = caller.read(FOLDER, Caller.lenient(JCRNodeWrapper.class));
        JCRPropertyWrapper property = Caller.lenient(JCRPropertyWrapper.class);
        when(folder.hasProperty("layout")).thenReturn(true);
        when(folder.getProperty("layout")).thenReturn(property);

        GqlSiteLayout reset = mutation.resetSiteLayout("digitall");

        assertThat(reset.isSaved()).isFalse();
        assertThat(reset.getJson()).isNull();
        verify(property).remove();
        verify(caller.session()).save();
    }

    @Test
    @DisplayName("saveSiteLayout says that the layout could not be saved when the repository refuses the write")
    void saveSiteLayout_reportsAFailureOfTheWrite() throws RepositoryException {
        Caller.grant(digitall, SiteFeatures.SETTINGS_PERMISSION);
        JCRNodeWrapper contents = caller.read("/sites/digitall/contents", Caller.lenient(JCRNodeWrapper.class));
        when(contents.addNode("content-governance", "jnt:contentFolder")).thenReturn(Caller.lenient(JCRNodeWrapper.class));
        doThrow(new AccessDeniedException("contents")).when(caller.session()).save();

        assertThatThrownBy(() -> mutation.saveSiteLayout("digitall", LAYOUT)).hasMessage("The layout could not be saved");
    }

    @Test
    @DisplayName("the defaults of the system site are saved by a server administrator only, and have no reset")
    void systemSite_isForAServerAdministrator() throws RepositoryException {
        JCRSiteNode system = caller.site("systemsite", "en");
        Caller.grant(system, SiteFeatures.SETTINGS_PERMISSION);
        JCRNodeWrapper root = Caller.lenient(JCRNodeWrapper.class);
        when(caller.session().getRootNode()).thenReturn(root);

        assertThatThrownBy(() -> mutation.saveSiteLayout("systemsite", LAYOUT)).hasMessage(SiteAccess.DENIED);
        verify(caller.session(), never()).save();
        assertThatThrownBy(() -> mutation.resetSiteLayout("systemsite"))
                .hasMessage("The defaults of the system site have no reset: save the order and the switches");

        Caller.grant(root, GqlContentGovernanceMutation.SERVER_PERMISSION);
        GqlSiteLayout saved = mutation.saveSiteLayout("systemsite", LAYOUT);

        assertThat(saved.isSaved()).as("no JSON is stored for the system site").isFalse();
        verify(caller.session()).save();
    }

    @Test
    @DisplayName("the defaults of the system site say when they could not be saved")
    void systemSite_reportsAFailureOfTheWrite() throws RepositoryException {
        caller.site("systemsite", "en");
        JCRNodeWrapper root = Caller.lenient(JCRNodeWrapper.class);
        Caller.grant(root, GqlContentGovernanceMutation.SERVER_PERMISSION);
        when(caller.session().getRootNode()).thenReturn(root);
        doThrow(new RepositoryException("down")).when(caller.session()).save();

        assertThatThrownBy(() -> mutation.saveSiteLayout("systemsite", LAYOUT)).hasMessage("The defaults could not be saved");
    }

    @Test
    @DisplayName("the mutations of the runs refuse the guest before they touch the store or render a page")
    void runMutations_refuseTheGuest() {
        caller.close();
        caller = Caller.guest();

        assertThatThrownBy(() -> mutation.saveAudit("/sites/digitall/home", "en", "{}", null)).hasMessage(SiteAccess.DENIED);
        assertThatThrownBy(() -> mutation.saveFindings("/sites/digitall/home", "en", "geo", "[]", null))
                .hasMessage(SiteAccess.DENIED);
        assertThatThrownBy(() -> mutation.runManualRules("/sites/digitall/home", "en", "writing", null, null))
                .hasMessage(SiteAccess.DENIED);
        verifyNoInteractions(audits, pages);
    }
}
