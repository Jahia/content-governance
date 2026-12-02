package org.jahia.community.contentgovernance.compliance.graphql;

import graphql.GraphQLContext;
import graphql.schema.DataFetchingEnvironment;
import org.jahia.community.contentgovernance.compliance.model.ComplianceReport;
import org.jahia.community.contentgovernance.compliance.model.ScanStatus;
import org.jahia.community.contentgovernance.compliance.model.SiteComplianceReport;
import org.jahia.community.contentgovernance.compliance.service.spi.ComplianceScanService;
import org.jahia.community.contentgovernance.graphql.Caller;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.jcr.RepositoryException;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The compliance scan, gated on the server (the invariant "Every endpoint checks the feature on the server"): a page
 * is scanned for whoever may edit it, a site for whoever may open jContent on it, on a site that enables the module
 * and keeps the compliance section on. One request runs a bounded number of scans.
 */
@ExtendWith(MockitoExtension.class)
class GqlComplianceScanTest {

    private static final String HOME = "/sites/digitall/home";
    private static final String DENIED = "Permission denied";
    private static final String NOT_ENABLED = "The compliance scan is not enabled on this site";

    @Mock
    private ComplianceScanService scanService;
    @InjectMocks
    private GqlComplianceScan query;

    private Caller caller;
    private JCRSiteNode digitall;
    private JCRNodeWrapper home;

    @BeforeEach
    void signIn() {
        caller = Caller.signedIn("jane");
        digitall = caller.site("digitall", "en", "fr");
        Caller.grant(digitall, GqlComplianceScan.SITE_PERMISSION);
        home = caller.page(digitall, HOME);
        Caller.grant(home, GqlComplianceScan.REQUIRED_PERMISSION);
    }

    @AfterEach
    void signOut() {
        caller.close();
    }

    private static ComplianceReport report(String path) {
        return new ComplianceReport(path, "fr", ScanStatus.SAFE, 4, false, List.of(), List.of());
    }

    private static SiteComplianceReport siteReport() {
        return new SiteComplianceReport("digitall", "fr", ScanStatus.NO_GLOSSARY, 2, 5, 0, false, List.of(), List.of(),
                List.of());
    }

    private static DataFetchingEnvironment request() {
        DataFetchingEnvironment environment = mock(DataFetchingEnvironment.class);
        when(environment.getGraphQlContext()).thenReturn(GraphQLContext.newContext().build());
        return environment;
    }

    @Test
    @DisplayName("scanPage scans a page that the caller may edit, in the content language, with the labels in their language")
    void scanPage_scansThePage() throws RepositoryException {
        when(scanService.scan(home, Locale.GERMAN, List.of("/sites/digitall/footer"))).thenReturn(report(HOME));

        GqlComplianceReport report = query.scanPage(HOME, "fr", "de", List.of("/sites/digitall/footer"), request());

        assertThat(report.getPagePath()).isEqualTo(HOME);
        assertThat(report.getStatus()).isEqualTo(GqlScanStatus.SAFE);
        verify(caller.factory()).getCurrentUserSession("default", Locale.FRENCH);
    }

    @Test
    @DisplayName("scanPage writes the labels in English when the language of the interface is missing or malformed")
    void scanPage_labelsInEnglishByDefault() throws RepositoryException {
        when(scanService.scan(home, Locale.ENGLISH, null)).thenReturn(report(HOME));

        query.scanPage(HOME, "en", null, null, null);
        query.scanPage(HOME, "en", "<b>", null, null);

        verify(scanService, times(2)).scan(home, Locale.ENGLISH, null);
    }

    @Test
    @DisplayName("scanPage refuses the guest, a page that the caller cannot read or edit, and a node that is not a page")
    void scanPage_refusals() throws RepositoryException {
        caller.page(digitall, "/sites/digitall/about");
        JCRNodeWrapper banner = caller.read("/sites/digitall/contents/banner", Caller.lenient(JCRNodeWrapper.class));
        Caller.grant(banner, GqlComplianceScan.REQUIRED_PERMISSION);

        assertThatThrownBy(() -> query.scanPage("/sites/digitall/about", "en", null, null, null)).hasMessage(DENIED);
        assertThatThrownBy(() -> query.scanPage("/sites/digitall/contents/banner", "en", null, null, null))
                .hasMessage(DENIED);
        assertThatThrownBy(() -> query.scanPage("/sites/digitall/secret", "en", null, null, null)).hasMessage(DENIED);
        caller.close();
        caller = Caller.guest();
        caller.page(caller.site("digitall", "en"), HOME);
        assertThatThrownBy(() -> query.scanPage(HOME, "en", null, null, null)).hasMessage(DENIED);
        verifyNoInteractions(scanService);
    }

    @ParameterizedTest(name = "\"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"e", "english", "en us", "fr'"})
    @DisplayName("scanPage and scanSite refuse a malformed content language before they read anything")
    void scan_refusesAMalformedLanguage(String language) throws RepositoryException {
        assertThatThrownBy(() -> query.scanPage(HOME, language, null, null, null)).hasMessage("Invalid language");
        assertThatThrownBy(() -> query.scanSite("digitall", language, null, null)).hasMessage("Invalid language");
        verify(caller.session(), never()).getNode(anyString());
    }

    @Test
    @DisplayName("scanPage refuses a site that switches the compliance section off, or does not enable the module")
    void scanPage_needsTheSectionOn() {
        caller.layout("digitall", "{\"off\":[\"compliance\"]}");
        JCRSiteNode other = caller.site("other", List.of("another-module"), "en");
        Caller.grant(caller.page(other, "/sites/other/home"), GqlComplianceScan.REQUIRED_PERMISSION);

        assertThatThrownBy(() -> query.scanPage(HOME, "en", null, null, null)).hasMessage(NOT_ENABLED);
        assertThatThrownBy(() -> query.scanPage("/sites/other/home", "en", null, null, null)).hasMessage(NOT_ENABLED);
        verifyNoInteractions(scanService);
    }

    @Test
    @DisplayName("scanPage refuses a page with no site, as a site that does not enable the scan")
    void scanPage_refusesAPageWithNoSite() throws RepositoryException {
        when(home.getResolveSite()).thenReturn(null);

        assertThatThrownBy(() -> query.scanPage(HOME, "en", null, null, null)).hasMessage(NOT_ENABLED);
    }

    @Test
    @DisplayName("scanPage says when the content could not be read")
    void scanPage_reportsAFailureOfTheRepository() throws RepositoryException {
        when(scanService.scan(home, Locale.ENGLISH, null)).thenThrow(new RepositoryException("down"));

        assertThatThrownBy(() -> query.scanPage(HOME, "en", null, null, null))
                .hasMessage("The scan could not read the content");
    }

    @Test
    @DisplayName("one request runs 5 page scans at most, whatever their aliases")
    void scanPage_fiveTimesPerRequest() throws RepositoryException {
        when(scanService.scan(home, Locale.ENGLISH, null)).thenReturn(report(HOME));
        DataFetchingEnvironment request = request();

        for (int i = 0; i < GqlComplianceScan.MAX_PAGE_SCANS_PER_REQUEST; i++) {
            query.scanPage(HOME, "en", null, null, request);
        }

        assertThatThrownBy(() -> query.scanPage(HOME, "en", null, null, request))
                .hasMessage("Too many scanPage in one request");
    }

    @Test
    @DisplayName("scanSite scans a site where the caller may open jContent, once per request")
    void scanSite_scansTheSiteOncePerRequest() throws RepositoryException {
        when(scanService.scanSite(digitall, Locale.FRENCH)).thenReturn(siteReport());
        DataFetchingEnvironment request = request();

        GqlSiteComplianceReport report = query.scanSite("digitall", "fr", "fr", request);

        assertThat(report.getSiteKey()).isEqualTo("digitall");
        assertThat(report.getStatus()).isEqualTo(GqlScanStatus.NO_GLOSSARY);
        assertThatThrownBy(() -> query.scanSite("digitall", "fr", "fr", request))
                .hasMessage("Too many scanSite in one request");
    }

    @ParameterizedTest(name = "\"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"../digitall", "digitall/home", "digi tall"})
    @DisplayName("scanSite refuses a malformed site key before it reads anything")
    void scanSite_refusesAMalformedKey(String siteKey) throws RepositoryException {
        assertThatThrownBy(() -> query.scanSite(siteKey, "en", null, null)).hasMessage(DENIED);
        verify(caller.session(), never()).getNode(anyString());
    }

    @Test
    @DisplayName("scanSite refuses a missing site, a node that is not a site, a site without jContent access, and the guest")
    void scanSite_refusals() {
        caller.read("/sites/folder", Caller.lenient(JCRNodeWrapper.class));
        caller.site("intranet", "en");

        assertThatThrownBy(() -> query.scanSite("missing", "en", null, null)).hasMessage(DENIED);
        assertThatThrownBy(() -> query.scanSite("folder", "en", null, null)).hasMessage(DENIED);
        assertThatThrownBy(() -> query.scanSite("intranet", "en", null, null)).hasMessage(DENIED);
        caller.close();
        caller = Caller.nobody();
        assertThatThrownBy(() -> query.scanSite("digitall", "en", null, null)).hasMessage(DENIED);
        verifyNoInteractions(scanService);
    }

    @Test
    @DisplayName("scanSite refuses a site that switches the compliance section off, and says when the content could not be read")
    void scanSite_needsTheSectionOn() throws RepositoryException {
        doThrow(new RepositoryException("down")).when(caller.session()).getNode("/sites/broken");
        assertThatThrownBy(() -> query.scanSite("broken", "en", null, null)).hasMessage("The scan could not read the content");
        caller.layout("digitall", "{\"off\":[\"compliance\"]}");
        assertThatThrownBy(() -> query.scanSite("digitall", "en", null, null)).hasMessage(NOT_ENABLED);
        verifyNoInteractions(scanService);
    }
}
