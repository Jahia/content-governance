/*
 * Copyright (C) 2026 - present Jahia Solutions Group SA. Licensed under the MIT License.
 */
package org.jahia.community.contentgovernance.html.render;

import org.junit.jupiter.api.Test;

import javax.servlet.DispatcherType;
import javax.servlet.ServletInputStream;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.security.Principal;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InProcessHttpTest {

    @Test
    void describesTheRenderServlet_andTheUserOfTheRender() {
        Principal editor = () -> "editor";
        HttpServletRequest request = InProcessHttp.request(new InProcessHttp.Target("/cms/render",
                "/default/fr/sites/digitall/home.html", "www.digitall.example", editor, Locale.FRENCH));

        // The context path of Jahia cannot be read here: the class Jahia does not load without the webapp
        assertEquals("/cms/render", request.getServletPath());
        assertEquals("HTTP/1.1", request.getProtocol());
        assertEquals("http", request.getScheme());
        assertEquals("127.0.0.1", request.getRemoteAddr());
        assertEquals("www.digitall.example", request.getLocalName());
        assertEquals(List.of(Locale.FRENCH), Collections.list(request.getLocales()));
        assertEquals("UTF-8", request.getCharacterEncoding());
        assertEquals(Map.of(), request.getParameterMap());
        assertSame(editor, request.getUserPrincipal());
        assertEquals("editor", request.getRemoteUser());
        assertFalse(request.isUserInRole("administrator"));
        assertEquals(DispatcherType.REQUEST, request.getDispatcherType());
    }

    @Test
    void carriesNoBody_andAnswersEveryOtherMethodWithAnEmptyValue() throws IOException {
        HttpServletRequest request = request();

        ServletInputStream input = request.getInputStream();
        assertEquals(-1, input.read());
        assertTrue(input.isFinished());
        assertTrue(input.isReady());
        assertNull(request.getReader().readLine());
        assertEquals(-1, request.getContentLength());
        assertEquals(-1L, request.getContentLengthLong());
        assertEquals(-1L, request.getDateHeader("If-Modified-Since"));
        assertFalse(request.getHeaders("Cookie").hasMoreElements());
        assertFalse(request.getParameterNames().hasMoreElements());
        assertNull(request.getRequestDispatcher(null));
        assertNull(request.getParameter("x"));
        assertNull(request.getContentType());
    }

    @Test
    void refusesTheMethodsThatNeedAClient() {
        HttpServletRequest request = request();
        assertThrows(IllegalStateException.class, () -> request.upgrade(null));
        assertThrows(IllegalStateException.class, () -> request.authenticate(null));
        assertThrows(IllegalStateException.class, () -> request.login("root", "root"));
    }

    @Test
    void listsAndRemovesTheAttributesOfTheRequest_andIsEqualToItselfOnly() {
        HttpServletRequest request = request();
        request.setAttribute("a", "1");
        request.setAttribute("b", "2");
        request.removeAttribute("a");

        assertEquals(List.of("b"), Collections.list(request.getAttributeNames()));
        assertEquals(request, request);
        assertNotEquals(request, request());
        assertEquals(System.identityHashCode(request), request.hashCode());
    }

    @Test
    void createsItsSessionOnDemand_andKeepsItForTheRequest() {
        HttpServletRequest request = request();
        assertFalse(request.isRequestedSessionIdValid());
        assertNull(request.getRequestedSessionId());

        String id = request.changeSessionId();
        HttpSession session = request.getSession(false);

        assertEquals(id, session.getId());
        assertEquals(id, request.getRequestedSessionId());
        assertTrue(session.isNew());
        assertEquals(session.getCreationTime(), session.getLastAccessedTime());
        session.putValue("a", 1);
        session.setAttribute("b", 2);
        assertEquals(1, session.getValue("a"));
        assertEquals(2, session.getValueNames().length);
        session.removeValue("a");
        assertEquals(List.of("b"), Collections.list(session.getAttributeNames()));
        session.setAttribute("b", null);
        assertNull(session.getAttribute("b"));
        session.setAttribute("c", 3);
        session.invalidate();
        assertNull(session.getAttribute("c"));
        assertEquals("InProcessHttpSession[" + id + "]", session.toString());
        assertEquals(session, request.getSession(true));
    }

    @Test
    void keepsTheWritesOfAView_andSendsNothing() throws IOException {
        HttpServletResponse response = InProcessHttp.response(Locale.ENGLISH);

        response.getWriter().write("<p>x</p>");
        response.getOutputStream().write('x');
        response.sendError(500);
        response.setLocale(Locale.GERMAN);

        assertEquals(500, response.getStatus());
        assertEquals(Locale.GERMAN, response.getLocale());
        assertEquals("UTF-8", response.getCharacterEncoding());
        assertEquals(8192, response.getBufferSize());
        assertEquals("/a", response.encodeRedirectURL("/a"));
        assertTrue(response.getOutputStream().isReady());
        assertFalse(response.containsHeader("Location"));
        assertTrue(response.getHeaderNames().isEmpty());
        assertNull(response.getHeader("Location"));
        assertEquals("InProcessHttpResponse[500]", response.toString());
        assertEquals(response, response);
    }

    private static HttpServletRequest request() {
        return InProcessHttp.request(new InProcessHttp.Target("/cms/render", "/default/en/sites/digitall/home.html",
                "www.digitall.example", null, Locale.FRENCH));
    }

    @Test
    void describesAGetOnTheServerOfTheSite() {
        HttpServletRequest request = request();
        assertEquals("GET", request.getMethod());
        assertEquals("www.digitall.example", request.getServerName());
        assertEquals(80, request.getServerPort());
        assertEquals("/default/en/sites/digitall/home.html", request.getPathInfo());
        assertEquals(Locale.FRENCH, request.getLocale());
        assertNull(request.getHeader("Cookie"));
        assertNull(request.getQueryString());
        assertFalse(request.isSecure());
        assertNull(request.getRemoteUser());
    }

    @Test
    void keepsTheAttributesOfTheRequestAndOfItsSession() {
        HttpServletRequest request = request();
        request.setAttribute("a", "1");
        assertEquals("1", request.getAttribute("a"));
        request.setAttribute("a", null);
        assertNull(request.getAttribute("a"));

        assertNull(request.getSession(false));
        HttpSession session = request.getSession();
        assertSame(session, request.getSession(false));
        assertTrue(request.isRequestedSessionIdValid());
        session.setAttribute("b", 2);
        assertEquals(2, session.getAttribute("b"));
        session.removeAttribute("b");
        assertNull(session.getAttribute("b"));
        assertEquals(60, session.getMaxInactiveInterval());
    }

    @Test
    void refusesAnAsynchronousRequest() {
        HttpServletRequest request = request();
        assertThrows(IllegalStateException.class, request::startAsync);
    }

    @Test
    void keepsTheStatusAndTheTypeOfTheResponse() throws IOException {
        HttpServletResponse response = InProcessHttp.response(Locale.ENGLISH);
        assertEquals(HttpServletResponse.SC_OK, response.getStatus());
        response.setStatus(404);
        response.setContentType("text/html");
        assertEquals(404, response.getStatus());
        assertEquals("text/html", response.getContentType());
        response.sendRedirect("/x");
        assertEquals(HttpServletResponse.SC_FOUND, response.getStatus());
        assertEquals("/x", response.encodeURL("/x"));
        assertFalse(response.isCommitted());
        assertNotEquals(response, InProcessHttp.response(Locale.ENGLISH));
    }
}
