package org.jahia.community.contentgovernance.geo.util;

import org.junit.jupiter.api.Test;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The request a scheduled scan hands to Jahia's outbound rewriter, which has no HTTP request of its own. The
 * rewriter reads the scheme, the host and the socket port off it, so a request-free url keeps all three.
 */
class MockHttpTest {

    @Test
    void theRequestAnswersWhatTheRewriterReads() {
        HttpServletRequest req = MockHttp.request("https", "www.acme.com", 8443, "/jahia");

        assertThat(req.getScheme()).isEqualTo("https");
        assertThat(req.getServerName()).isEqualTo("www.acme.com");
        assertThat(req.getServerPort()).isEqualTo(8443);
        assertThat(req.getLocalPort()).as("PublicUrls.base reads the socket port").isEqualTo(8443);
        assertThat(req.getContextPath()).isEqualTo("/jahia");
        assertThat(req.isSecure()).isTrue();
        assertThat(req.getMethod()).isEqualTo("GET");
        assertThat(req.getCharacterEncoding()).isEqualTo("UTF-8");
        assertThat(req.getRequestURI()).isEqualTo("/jahia/");
        assertThat(req.getRequestURL()).hasToString("https://www.acme.com:8443/jahia/");
        assertThat(req.getQueryString()).isNull();
        assertThat(req.getPathInfo()).isNull();
        assertThat(req.getServletPath()).isNull();
        assertThat(Collections.list(req.getHeaderNames())).isEmpty();
        assertThat(req.toString()).isEqualTo("MockHttp.request(https://www.acme.com:8443/jahia)");
        // Anything else answers the default of its type rather than failing the rewrite.
        assertThat(req.getHeader("Host")).isNull();
        assertThat(req.getContentLength()).isZero();
        assertThat(req.isRequestedSessionIdValid()).isFalse();
    }

    @Test
    void aPlainRequestWithNoContextIsNotSecure() {
        HttpServletRequest req = MockHttp.request("http", "localhost", 8080, null);

        assertThat(req.isSecure()).isFalse();
        assertThat(req.getContextPath()).isEmpty();
        assertThat(req.getRequestURI()).isEqualTo("/");
    }

    @Test
    void theRequestKeepsItsAttributes() {
        HttpServletRequest req = MockHttp.request("http", "localhost", 8080, "");

        req.setAttribute("a", 1);
        req.setAttribute("b", "two");
        assertThat(req.getAttribute("a")).isEqualTo(1);
        assertThat(Collections.list(req.getAttributeNames())).containsExactlyInAnyOrder("a", "b");
        req.removeAttribute("a");
        assertThat(req.getAttribute("a")).isNull();
    }

    @Test
    void theResponseGivesEveryUrlBackUnchanged() {
        HttpServletResponse resp = MockHttp.response();

        assertThat(resp.encodeURL("/a")).isEqualTo("/a");
        assertThat(resp.encodeRedirectURL("/b")).isEqualTo("/b");
        assertThat(resp.getCharacterEncoding()).isEqualTo("UTF-8");
        assertThat(resp.isCommitted()).isFalse();
        assertThat(resp.getStatus()).isZero();
        assertThat(resp.getContentType()).isNull();
        assertThat(resp.toString()).isEqualTo("MockHttp.response()");
    }
}
