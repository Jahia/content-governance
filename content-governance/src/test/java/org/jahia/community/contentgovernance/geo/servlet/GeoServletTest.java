package org.jahia.community.contentgovernance.geo.servlet;

import org.jahia.community.contentgovernance.geo.util.SiteScope;
import org.jahia.community.contentgovernance.settings.Features;
import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.json.JSONObject;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.jcr.PathNotFoundException;
import javax.jcr.RepositoryException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * What every servlet of GEO readiness does before it does anything of its own: who is calling, whether the
 * body is a same-site JSON call, whether the path and the language are well formed, and whether the caller holds
 * the dashboard's permission on a site that keeps GEO on. Each servlet's own test then only proves that it goes
 * through these.
 */
class GeoServletTest {

    private static final String JSON = "application/json";

    @Nested
    class TheAnswer {

        @Test
        void isJsonThatNoCacheKeepsAndNoBrowserSniffs() throws IOException {
            Exchange e = Exchange.get();

            GeoServlet.writeJson(e.resp, 200, new JSONObject().put("ok", true));

            // These endpoints echo text read from the site checked, so a sniffed answer would be an XSS, and a
            // front cache that keeps one user's answer would serve it to the next.
            assertThat(e.status()).isEqualTo(200);
            assertThat(e.json().getBoolean("ok")).isTrue();
            verify(e.resp).setContentType("application/json;charset=UTF-8");
            verify(e.resp).setHeader("X-Content-Type-Options", "nosniff");
            verify(e.resp).setHeader("Cache-Control", "no-store, private, max-age=0");
            verify(e.resp).setHeader("Vary", "Cookie");
        }

        @Test
        void aRefusalCarriesItsStatusAndOneErrorMessage() throws IOException {
            Exchange e = Exchange.get();

            GeoServlet.deny(e.resp, 418, "no coffee");

            assertThat(e.status()).isEqualTo(418);
            assertThat(e.json().keySet()).containsExactly("error");
            assertThat(e.error()).isEqualTo("no coffee");
        }
    }

    @Nested
    class TheBody {

        @Test
        void isReadAsUtf8UpToItsLimit() throws IOException {
            byte[] bytes = "{\"t\":\"été\"}".getBytes(StandardCharsets.UTF_8);

            assertThat(GeoServlet.read(new ByteArrayInputStream(bytes), bytes.length)).isEqualTo("{\"t\":\"été\"}");
        }

        @Test
        void oneByteOverTheLimitIsRefusedRatherThanCut() {
            // A cut body reached the parser and came back as a syntax error that was not there.
            byte[] bytes = new byte[101];

            assertThatThrownBy(() -> GeoServlet.read(new ByteArrayInputStream(bytes), 100))
                    .isInstanceOf(IOException.class)
                    .hasMessage("body too large");
        }

        @Test
        void aBodyLargerThanOneBufferIsReadWhole() throws IOException {
            String big = "x".repeat(20_000);

            assertThat(GeoServlet.read(new ByteArrayInputStream(big.getBytes(StandardCharsets.UTF_8)), 20_000))
                    .isEqualTo(big);
        }
    }

    @Nested
    class TheJsonGuard {

        @Test
        void aSameSiteJsonCallIsParsedAndNotAnswered() throws IOException {
            Exchange e = Exchange.post(new JSONObject().put("action", "status"))
                    .header("Sec-Fetch-Site", "same-origin");

            JSONObject body = GeoServlet.jsonBody(e.req, e.resp, 1000);

            assertThat(body.getString("action")).isEqualTo("status");
            verify(e.resp, never()).setStatus(anyInt());
        }

        @Test
        void aCrossSiteCallIsRefusedBeforeItsBodyIsRead() throws IOException {
            Exchange e = Exchange.post(new JSONObject()).header("Sec-Fetch-Site", "cross-site");

            assertThat(GeoServlet.jsonBody(e.req, e.resp, 1000)).isNull();

            assertThat(e.status()).isEqualTo(403);
            assertThat(e.error()).isEqualTo("cross-site request refused");
            verify(e.req, never()).getInputStream();
        }

        @Test
        void theSiteIsCheckedBeforeTheMediaType() throws IOException {
            // A form post from another site is refused as cross-site, not as a wrong media type.
            Exchange e = Exchange.post("text/plain", "{}").header("Origin", "https://evil.example")
                    .header("Host", "www.example.com");

            assertThat(GeoServlet.isJsonRequest(e.req, e.resp)).isFalse();

            assertThat(e.status()).isEqualTo(403);
        }

        @ParameterizedTest
        @ValueSource(strings = {"text/plain", "text/plain; application/json", "application/x-www-form-urlencoded",
                "multipart/form-data"})
        void whatABrowserSendsWithoutAPreflightIsRefused(String type) throws IOException {
            Exchange e = Exchange.post(type, "{}");

            assertThat(GeoServlet.jsonBody(e.req, e.resp, 1000)).isNull();

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("json required");
            verify(e.req, never()).getInputStream();
        }

        @Test
        void aMissingContentTypeIsRefused() throws IOException {
            Exchange e = Exchange.post((String) null, "{}");

            assertThat(GeoServlet.isJsonRequest(e.req, e.resp)).isFalse();

            assertThat(e.status()).isEqualTo(400);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "not json", "[1,2]", "{\"a\":"})
        void aBodyThatIsNotAJsonObjectIsMalformed(String body) throws IOException {
            Exchange e = Exchange.post(JSON, body);

            assertThat(GeoServlet.jsonBody(e.req, e.resp, 1000)).isNull();

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("malformed body");
        }

        @Test
        void aBodyOverTheLimitIsRefused() throws IOException {
            Exchange e = Exchange.post(new JSONObject().put("a", "x".repeat(100)));

            assertThat(GeoServlet.jsonBody(e.req, e.resp, 50)).isNull();

            assertThat(e.status()).isBetween(400, 499);
        }
    }

    @Nested
    class TheCaller {

        @Test
        void anEditorIsReturnedAndNothingIsAnswered() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                Exchange e = Exchange.get();

                assertThat(GeoServlet.requireUser(e.resp)).isSameAs(repo.user);

                verify(e.resp, never()).setStatus(anyInt());
            }
        }

        @Test
        void theGuestIsRefused401() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                repo.asGuest();
                Exchange e = Exchange.get();

                assertThat(GeoServlet.requireUser(e.resp)).isNull();

                assertThat(e.status()).isEqualTo(401);
                assertThat(e.error()).isEqualTo("authentication required");
            }
        }

        @Test
        void noUserIsRefused401() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                repo.asNobody();
                Exchange e = Exchange.get();

                assertThat(GeoServlet.requireUser(e.resp)).isNull();

                assertThat(e.status()).isEqualTo(401);
            }
        }

        @Test
        void aFactoryThatThrowsMeansNobodyRatherThanAStackTrace() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                when(repo.factory.getCurrentUser()).thenThrow(new IllegalStateException("no thread context"));

                assertThat(GeoServlet.currentUser()).isNull();
            }
        }
    }

    @Nested
    class ThePathAndTheLanguage {

        @Test
        void aPageOfASiteAndALanguagePass() throws IOException {
            Exchange e = Exchange.get();

            assertThat(GeoServlet.isWellFormed("/sites/acme/home", "pt_BR", e.resp)).isTrue();

            verify(e.resp, never()).setStatus(anyInt());
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"/sites", "sites/acme", "/users/jane", "/sitesx/acme"})
        void aPathOutsideTheSitesIsRefused(String path) throws IOException {
            Exchange e = Exchange.get();

            assertThat(GeoServlet.isWellFormed(path, "en", e.resp)).isFalse();

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("path required");
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"../en", "en/fr", "e"})
        void aLanguageThatIsNotOneIsRefused(String language) throws IOException {
            // It becomes a node name under a system session further down.
            Exchange e = Exchange.get();

            assertThat(GeoServlet.isWellFormed("/sites/acme", language, e.resp)).isFalse();

            assertThat(e.status()).isEqualTo(400);
            assertThat(e.error()).isEqualTo("language required");
        }
    }

    /** The gate of both GET handlers, which went through {@code SiteScope.require} after JAHIA-SEC-432. */
    @Nested
    class TheDashboardGate {

        @Test
        void aPublisherOfTheSiteGetsTheSiteOfThePage() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                repo.grant("publish");
                Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en");

                assertThat(GeoServlet.requireDashboard(e.req, e.resp)).isEqualTo(SiteFixture.SITE);

                verify(e.resp, never()).setStatus(anyInt());
                repo.features.verify(() -> SiteFeatures.isEnabled(SiteFixture.SITE, Features.GEO));
            }
        }

        @Test
        void anEditorWithoutPublishIsRefused() throws Exception {
            // Contributors hold publication-start on a stock site; the dashboard asks for publish only.
            try (SiteFixture repo = new SiteFixture()) {
                repo.grant("publication-start", "jcr:read_default");
                Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en");

                assertThat(GeoServlet.requireDashboard(e.req, e.resp)).isNull();

                assertThat(e.status()).isEqualTo(403);
                assertThat(e.error()).isEqualTo("cannot read node");
            }
        }

        @Test
        void aSiteThatSwitchedGeoOffAnswersAsAMissingNode() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                repo.grant("publish").switchOff(Features.GEO);
                Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en");

                assertThat(GeoServlet.requireDashboard(e.req, e.resp)).isNull();

                assertThat(e.status()).isEqualTo(403);
                assertThat(e.error()).isEqualTo("cannot read node");
            }
        }

        @Test
        void aMissingNodeAnswersAsAMissingPermission() throws Exception {
            // Told apart, the two answers would say whether a site exists to someone not allowed to know.
            try (SiteFixture repo = new SiteFixture()) {
                when(repo.edit.getNode("/sites/other")).thenThrow(new PathNotFoundException("/sites/other"));
                Exchange e = Exchange.get("path", "/sites/other", "language", "en");

                assertThat(GeoServlet.requireDashboard(e.req, e.resp)).isNull();

                assertThat(e.status()).isEqualTo(403);
                assertThat(e.error()).isEqualTo("cannot read node");
            }
        }

        @Test
        void aNodeThatResolvesToNoSiteIsRefused() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                repo.grant("publish");
                when(repo.page.getResolveSite()).thenReturn(null);
                Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en");

                assertThat(GeoServlet.requireDashboard(e.req, e.resp)).isNull();

                assertThat(e.status()).isEqualTo(403);
            }
        }

        @Test
        void theSystemSiteIsNotTakenForTheSiteAskedAbout() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                repo.grant("publish");
                when(repo.site.isNodeType("jnt:virtualsite")).thenReturn(false);
                Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en");

                assertThat(GeoServlet.requireDashboard(e.req, e.resp)).isNull();

                assertThat(e.status()).isEqualTo(403);
            }
        }

        @Test
        void aRepositoryFailureIs500WithoutItsMessage() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                when(repo.edit.getNode(SiteFixture.PAGE)).thenThrow(new RepositoryException("secret detail"));
                Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en");

                assertThat(GeoServlet.requireDashboard(e.req, e.resp)).isNull();

                assertThat(e.status()).isEqualTo(500);
                assertThat(e.error()).isEqualTo("operation failed");
            }
        }

        @Test
        void theGuestIsRefusedBeforeAnyNodeIsRead() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                repo.asGuest().grant("publish");
                Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "en");

                assertThat(GeoServlet.requireDashboard(e.req, e.resp)).isNull();

                assertThat(e.status()).isEqualTo(401);
                verify(repo.edit, never()).getNode(SiteFixture.PAGE);
            }
        }

        @Test
        void aMalformedLanguageIsRefusedBeforeAnyNodeIsRead() throws Exception {
            try (SiteFixture repo = new SiteFixture()) {
                repo.grant("publish");
                Exchange e = Exchange.get("path", SiteFixture.PAGE, "language", "../../x");

                assertThat(GeoServlet.requireDashboard(e.req, e.resp)).isNull();

                assertThat(e.status()).isEqualTo(400);
                verify(repo.edit, never()).getNode(SiteFixture.PAGE);
            }
        }

        @Test
        void theDashboardPermissionIsPublishAlone() {
            assertThat(SiteScope.DASHBOARD).containsExactly("publish");
        }
    }

    @Nested
    class TheRateLimit {

        /** The clock of the servlet, which a test moves instead of sleeping */
        private long time = 1_000_000L;

        private final GeoServlet servlet = new GeoServlet() {
            @Override
            protected long now() {
                return time;
            }
        };

        @Test
        void allowsMaxCallsThenRefuses() {
            for (int i = 0; i < 3; i++) {
                assertThat(servlet.rateLimitOk("/users/jane", 60_000, 3)).isTrue();
            }
            assertThat(servlet.rateLimitOk("/users/jane", 60_000, 3)).isFalse();
        }

        @Test
        void countsEachUserApart() {
            assertThat(servlet.rateLimitOk("/users/jane", 60_000, 1)).isTrue();
            assertThat(servlet.rateLimitOk("/users/jane", 60_000, 1)).isFalse();
            assertThat(servlet.rateLimitOk("/users/john", 60_000, 1)).isTrue();
        }

        @Test
        void zeroBlocksEveryCall() {
            // RATE_MAX_CALLS has no minimum: an administrator who sets 0 switches the crawler check off.
            assertThat(servlet.rateLimitOk("/users/jane", 60_000, 0)).isFalse();
        }

        @Test
        void eachServletHasItsOwnBudget() {
            GeoServlet other = new GeoServlet() {
            };
            assertThat(servlet.rateLimitOk("/users/jane", 60_000, 1)).isTrue();

            assertThat(other.rateLimitOk("/users/jane", 60_000, 1)).isTrue();
        }

        @Test
        void callsOlderThanTheWindowNoLongerCount() {
            assertThat(servlet.rateLimitOk("/users/jane", 200, 1)).isTrue();
            time += 200;
            assertThat(servlet.rateLimitOk("/users/jane", 200, 1)).isFalse();
            time += 1;

            assertThat(servlet.rateLimitOk("/users/jane", 200, 1)).isTrue();
        }
    }
}
