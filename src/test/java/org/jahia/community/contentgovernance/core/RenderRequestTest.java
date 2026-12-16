package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Locale;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

class RenderRequestTest {

    private static final String PATH = "/default/fr/sites/digitall/home.html";

    @Test
    void theRequestCarriesTheAddressOfTheContributorsRequest() {
        HttpServletRequest request = new RenderRequest(
                        new RequestUrl("https", "cms.example.com", 8443, "/jahia"),
                        "/cms/render",
                        PATH,
                        Locale.FRENCH,
                        null)
                .request();

        assertEquals("https", request.getScheme());
        assertTrue(request.isSecure());
        assertEquals("cms.example.com", request.getServerName());
        assertEquals(8443, request.getServerPort());
        assertEquals("/jahia", request.getContextPath());
        assertEquals("/cms/render", request.getServletPath());
        assertEquals(PATH, request.getPathInfo());
        assertEquals("/jahia/cms/render" + PATH, request.getRequestURI());
        assertEquals(
                "https://cms.example.com:8443/jahia/cms/render" + PATH,
                request.getRequestURL().toString());
        assertEquals(Locale.FRENCH, request.getLocale());
    }

    @Test
    void aDefaultPortStaysOutOfTheUrl() {
        HttpServletRequest request = new RenderRequest(
                        new RequestUrl("http", "localhost", 80, ""), "/cms/render", PATH, Locale.ENGLISH, null)
                .request();

        assertEquals(
                "http://localhost/cms/render" + PATH, request.getRequestURL().toString());
    }

    @Test
    void theRequestKeepsItsAttributesAndTheResponseItsBodyAndStatus() throws IOException {
        RenderRequest http = new RenderRequest(
                new RequestUrl("http", "localhost", 8080, ""), "/cms/render", PATH, Locale.ENGLISH, null);
        HttpServletRequest request = http.request();
        HttpServletResponse response = http.response();

        request.setAttribute("templateSet", "x");
        request.removeAttribute("templateSet");
        response.getWriter().write("<html></html>");
        response.sendError(404);

        assertNull(request.getAttribute("templateSet"));
        assertEquals("<html></html>", http.body());
        assertEquals(404, http.status());
    }
}
