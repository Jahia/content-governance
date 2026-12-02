package org.jahia.community.contentgovernance.geo.servlet;

import org.jahia.community.contentgovernance.geo.check.RobotsEditor;
import org.jahia.community.contentgovernance.geo.config.GeoReadinessConfigService;
import org.jahia.community.contentgovernance.geo.util.SitePages;
import org.jahia.community.contentgovernance.settings.Features;
import org.jahia.services.content.JCRPropertyWrapper;
import org.jahia.services.content.JCRPublicationService;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import javax.jcr.AccessDeniedException;
import javax.jcr.RepositoryException;
import java.util.Collections;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The one endpoint of GEO readiness that writes: robots.txt is previewed against what is stored, written exactly
 * as the editor approved it, then published; llms.txt is only read.
 */
class SiteFilesServletTest {

    private final SiteFilesServlet servlet = new SiteFilesServlet(mock(GeoReadinessConfigService.class));

    private SiteFixture repo;
    private MockedStatic<SitePages> sitePages;
    private MockedStatic<JCRPublicationService> publications;
    private final JCRPublicationService publication = mock(JCRPublicationService.class);

    @BeforeEach
    void setUp() throws RepositoryException {
        repo = new SiteFixture().grant("publish");
        sitePages = mockStatic(SitePages.class);
        publications = mockStatic(JCRPublicationService.class);
        publications.when(JCRPublicationService::getInstance).thenReturn(publication);
        sitePages.when(() -> SitePages.homeOf(repo.site)).thenReturn(repo.page);
        when(repo.site.getIdentifier()).thenReturn("site-uuid");
    }

    @AfterEach
    void tearDown() {
        publications.close();
        sitePages.close();
        repo.close();
    }

    private static JSONObject ask(String action) {
        return new JSONObject().put("action", action).put("path", SiteFixture.PAGE).put("language", "en");
    }

    private Exchange post(JSONObject body) {
        Exchange e = Exchange.post(body);
        servlet.doPost(e.req, e.resp);
        return e;
    }

    private void storedRobots(String text) throws RepositoryException {
        JCRPropertyWrapper property = mock(JCRPropertyWrapper.class);
        when(property.getString()).thenReturn(text);
        when(repo.site.hasProperty("j:robots")).thenReturn(true);
        when(repo.site.getProperty("j:robots")).thenReturn(property);
    }

    @Nested
    class TheGate {

        @Test
        void theGuestIsRefused401() {
            repo.asGuest();

            Exchange e = post(ask("applyRobots").put("content", "User-agent: *"));

            assertThat(e.status()).isEqualTo(401);
            assertThat(e.error()).isEqualTo("authentication required");
        }

        @Test
        void noUserIsRefused401() {
            repo.asNobody();

            assertThat(post(ask("readLlms")).status()).isEqualTo(401);
        }

        @Test
        void aCrossSiteWriteIsRefusedBeforeAnythingIsRead() throws RepositoryException {
            Exchange e = Exchange.post(ask("applyRobots").put("content", "User-agent: *\nDisallow: /"))
                    .header("Sec-Fetch-Site", "same-site");

            servlet.doPost(e.req, e.resp);

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("cross-site request refused");
            verify(repo.site, never()).setProperty(anyString(), anyString());
        }

        @Test
        void aFormPostIsRefused400() {
            Exchange e = Exchange.post("application/x-www-form-urlencoded", ask("readLlms").toString());

            servlet.doPost(e.req, e.resp);

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("json required");
        }

        @Test
        void aPathOutsideTheSitesIsRefused400() {
            Exchange e = post(ask("readLlms").put("path", "/"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("path required");
        }

        @Test
        void aLanguageThatIsAPathIsRefused400() {
            Exchange e = post(ask("readLlms").put("language", "../en"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("language required");
        }

        @Test
        void aSiteThatSwitchedGeoOffIsRefused403() throws RepositoryException {
            repo.switchOff(Features.GEO);

            Exchange e = post(ask("applyRobots").put("content", "User-agent: *"));

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("not allowed");
            verify(repo.site, never()).setProperty(anyString(), anyString());
        }

        @Test
        void anEditorWithoutPublishIsRefused403() throws RepositoryException {
            when(repo.site.hasPermission("publish")).thenReturn(false);

            Exchange e = post(ask("applyRobots").put("content", "User-agent: *"));

            assertThat(e.status()).isEqualTo(403);
            verify(repo.site, never()).setProperty(anyString(), anyString());
        }

        @Test
        void anUnknownActionIsRefused400AfterTheGate() {
            Exchange e = post(ask("applyLlms").put("content", "# Acme"));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("unknown action");
        }
    }

    @Nested
    class ReadLlms {

        @Test
        void readsThePublishedFileWhereTheLlmsModuleServesIt() throws RepositoryException {
            JCRPropertyWrapper property = mock(JCRPropertyWrapper.class);
            when(property.getString()).thenReturn("# Acme\n> What we do");
            when(repo.site.isNodeType("jmix:llms")).thenReturn(true);
            when(repo.site.hasProperty("j:llms")).thenReturn(true);
            when(repo.site.getProperty("j:llms")).thenReturn(property);
            when(repo.site.getInstalledModulesWithAllDependencies()).thenReturn(Set.of("llms", "content-governance"));

            JSONObject answer = post(ask("readLlms")).json();

            assertThat(answer.getString("siteKey")).isEqualTo("acme");
            assertThat(answer.getBoolean("moduleEnabled")).isTrue();
            assertThat(answer.getString("content")).isEqualTo("# Acme\n> What we do");
            assertThat(answer.getBoolean("placeholder")).isFalse();
            verify(repo.live).getNode(SiteFixture.PAGE);
        }

        @Test
        void theAutocreatedTitleIsAPlaceholderNotAFile() throws RepositoryException {
            JCRPropertyWrapper property = mock(JCRPropertyWrapper.class);
            when(property.getString()).thenReturn("  # Title \n");
            when(repo.site.isNodeType("jmix:llms")).thenReturn(true);
            when(repo.site.hasProperty("j:llms")).thenReturn(true);
            when(repo.site.getProperty("j:llms")).thenReturn(property);

            JSONObject answer = post(ask("readLlms")).json();

            assertThat(answer.getBoolean("placeholder")).isTrue();
        }

        @Test
        void aSiteWithoutTheFileAnswersNullContent() {
            when(repo.site.getInstalledModulesWithAllDependencies()).thenReturn(Collections.emptySet());

            JSONObject answer = post(ask("readLlms")).json();

            assertThat(answer.isNull("content")).isTrue();
            assertThat(answer.getBoolean("placeholder")).isFalse();
            assertThat(answer.getBoolean("moduleEnabled")).isFalse();
        }
    }

    @Nested
    class PreviewRobots {

        @Test
        void proposesTheDecisionsWithoutWritingAnything() throws RepositoryException {
            storedRobots("User-agent: *\nAllow: /\n");
            when(repo.site.isNodeType("jmix:robots")).thenReturn(true);
            when(repo.site.hasPermission("jcr:modifyProperties")).thenReturn(true);

            JSONObject answer = post(ask("previewRobots")
                    .put("decisions", new JSONObject().put("GPTBot", RobotsEditor.BLOCK))).json();

            assertThat(answer.getString("siteKey")).isEqualTo("acme");
            assertThat(answer.getString("homePath")).isEqualTo(SiteFixture.PAGE);
            assertThat(answer.getString("current")).isEqualTo("User-agent: *\nAllow: /\n");
            assertThat(answer.getString("proposed")).contains("GPTBot").contains("Disallow: /");
            assertThat(answer.getBoolean("changed")).isTrue();
            assertThat(answer.getBoolean("mixinPresent")).isTrue();
            assertThat(answer.getBoolean("currentIsPlaceholder")).isFalse();
            assertThat(answer.getBoolean("canWrite")).isTrue();
            verify(repo.site, never()).setProperty(anyString(), anyString());
            verify(repo.edit, never()).save();
        }

        @Test
        void eachCrawlerSaysWhereTheStoredFileLeavesIt() throws RepositoryException {
            storedRobots("User-agent: GPTBot\nDisallow: /\n");

            JSONArray agents = post(ask("previewRobots")).json().getJSONArray("agents");

            JSONObject gpt = null;
            for (int i = 0; i < agents.length(); i++) {
                if ("GPTBot".equals(agents.getJSONObject(i).getString("token"))) {
                    gpt = agents.getJSONObject(i);
                }
            }
            assertThat(gpt).isNotNull();
            assertThat(gpt.getString("name")).isEqualTo("GPTBot");
            assertThat(gpt.getBoolean("named")).isTrue();
            assertThat(gpt.getString("current")).isEqualTo(RobotsEditor.BLOCK);
            assertThat(gpt.getString("purpose")).isEqualTo("training");
            assertThat(agents.length()).isGreaterThan(1);
        }

        @Test
        void noDecisionChangesNothingAndTheDefaultIsAPlaceholder() throws RepositoryException {
            storedRobots("User-agent: *");
            sitePages.when(() -> SitePages.homeOf(repo.site)).thenReturn(null);

            JSONObject answer = post(ask("previewRobots")).json();

            assertThat(answer.getString("proposed")).isEqualTo("User-agent: *");
            assertThat(answer.getBoolean("changed")).isFalse();
            assertThat(answer.getBoolean("currentIsPlaceholder")).isTrue();
            assertThat(answer.isNull("homePath")).isTrue();
            assertThat(answer.getBoolean("canWrite")).isFalse();
            assertThat(answer.getBoolean("mixinPresent")).isFalse();
        }

        @Test
        void aSiteWithNoFileStartsFromEmpty() {
            JSONObject answer = post(ask("previewRobots")).json();

            assertThat(answer.getString("current")).isEmpty();
        }
    }

    @Nested
    class ApplyRobots {

        @Test
        void writesExactlyTheTextThenSavesThenPublishesTheSiteInThatLanguage() throws RepositoryException {
            String text = "User-agent: GPTBot\nDisallow: /\n# café\n";

            Exchange e = post(ask("applyRobots").put("content", text));

            assertThat(e.status()).isEqualTo(200);
            JSONObject answer = e.json();
            assertThat(answer.getBoolean("written")).isTrue();
            assertThat(answer.getString("sitePath")).isEqualTo(SiteFixture.SITE);
            assertThat(answer.getInt("bytes")).isEqualTo(text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
            InOrder order = inOrder(repo.site, repo.edit, publication);
            // Without the mixin the robots module has nothing to serve, however good the text.
            order.verify(repo.site).addMixin("jmix:robots");
            order.verify(repo.site).setProperty("j:robots", text);
            order.verify(repo.edit).save();
            order.verify(publication).publishByMainId("site-uuid", "default", "live", Collections.singleton("en"),
                    false, null);
        }

        @Test
        void aSiteThatHasTheMixinKeepsIt() throws RepositoryException {
            when(repo.site.isNodeType("jmix:robots")).thenReturn(true);

            post(ask("applyRobots").put("content", "User-agent: *"));

            verify(repo.site, never()).addMixin(anyString());
            verify(repo.site).setProperty("j:robots", "User-agent: *");
        }

        @Test
        void anEmptyTextIsRefused400AndNothingIsWritten() throws RepositoryException {
            // It answered 200 with an error object once, and the dashboard reported an empty write as a success.
            Exchange e = post(ask("applyRobots").put("content", "  \n "));

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("empty content");
            verify(repo.site, never()).setProperty(anyString(), anyString());
            verify(publication, never()).publishByMainId(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any());
        }

        @Test
        void aCallerWhoCannotWriteTheSiteIsRefused403() throws RepositoryException {
            when(repo.site.setProperty("j:robots", "User-agent: *")).thenThrow(new AccessDeniedException("read only"));

            Exchange e = post(ask("applyRobots").put("content", "User-agent: *"));

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("not allowed");
            verify(publication, never()).publishByMainId(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any());
        }

        @Test
        void aFailedPublicationIs500WithoutItsMessage() throws RepositoryException {
            org.mockito.Mockito.doThrow(new RepositoryException("secret detail")).when(publication)
                    .publishByMainId(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any());

            Exchange e = post(ask("applyRobots").put("content", "User-agent: *"));

            assertThat(e.status()).isEqualTo(500);
            assertThat(e.error()).isEqualTo("operation failed");
        }
    }
}
