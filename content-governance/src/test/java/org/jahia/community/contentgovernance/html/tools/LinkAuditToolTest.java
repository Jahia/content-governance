/*
 * Copyright (C) 2026 - present Jahia Solutions Group SA. Licensed under the MIT License.
 */
package org.jahia.community.contentgovernance.html.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.html.links.LinkCheck;
import org.jahia.community.contentgovernance.html.rules.Scope;
import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.jahia.modules.mcp.spi.tool.ToolContext;
import org.jahia.modules.mcp.spi.tool.ToolError;
import org.jahia.modules.mcp.spi.tool.ToolResult;
import org.jahia.modules.mcp.spi.tool.ToolSafety;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.jcr.RepositoryException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@code audit.links}: who may check the links of a page, on which site, and the shape of the answer that an agent
 * reads. The external links are called after the session of the user is closed.
 */
class LinkAuditToolTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PAGE = "/sites/digitall/home/about";

    private MockedStatic<SiteFeatures> features;
    private JCRSessionWrapper session;
    private JCRNodeWrapper site;
    private HtmlCheck check;
    private Context ctx;

    @BeforeEach
    void openTheSessionOfAnEditor() throws RepositoryException {
        features = mockStatic(SiteFeatures.class);
        features.when(() -> SiteFeatures.isEnabled("/sites/digitall", LinkAuditTool.NAME)).thenReturn(true);
        session = mock(JCRSessionWrapper.class);
        site = mock(JCRNodeWrapper.class);
        when(session.nodeExists("/sites/digitall")).thenReturn(true);
        when(session.getNode("/sites/digitall")).thenReturn(site);
        when(site.hasPermission(AuditTools.ACCESS)).thenReturn(true);
        check = mock(HtmlCheck.class);
        ctx = new Context(session);
    }

    @AfterEach
    void closeFeatures() {
        features.close();
    }

    private static JsonNode input(String path, String locale) {
        return MAPPER.createObjectNode().put(AuditTools.PATH, path).put(AuditTools.LOCALE, locale);
    }

    private static HtmlCheck.Rendered rendered() {
        return new HtmlCheck.Rendered(PAGE, "jnt:page", Scope.PAGE, Jsoup.parse("<a href='/x'>x</a>"), Set.of("localhost"),
                Map.of());
    }

    @Test
    void declaresAReadOnlyTool() {
        LinkAuditTool tool = new LinkAuditTool(check);

        assertEquals("audit.links", tool.name());
        assertEquals(ToolSafety.READ_ONLY, tool.safety());
        assertTrue(tool.tags().contains("read-only"));
        assertEquals(List.of("path", "locale"), MAPPER.convertValue(tool.inputSchema().path("required"), List.class));
        assertFalse(tool.inputSchema().path("additionalProperties").asBoolean());
        assertTrue(tool.description().contains(String.valueOf(LinkCheck.MAX_EXTERNAL_LINKS)));
    }

    @Test
    void anInvalidInput_isRefusedWithoutASession_andTheCallIsRecorded() {
        ToolResult result = new LinkAuditTool(check).execute(input("/modules/x", "en"), ctx);

        assertEquals(ToolError.CODE_VALIDATION, result.error().code());
        assertEquals(List.of(Map.of("ok", false, "path", "")), ctx.events);
        assertEquals(0, ctx.sessions);
        verifyNoInteractions(check);
    }

    @Test
    void aSiteThatTheUserCannotOpen_andAMissingSite_getTheSameAnswer() throws RepositoryException {
        when(site.hasPermission(AuditTools.ACCESS)).thenReturn(false);
        ToolResult forbidden = new LinkAuditTool(check).execute(input(PAGE, "en"), ctx);

        when(session.nodeExists("/sites/digitall")).thenReturn(false);
        ToolResult missing = new LinkAuditTool(check).execute(input(PAGE, "en"), ctx);

        assertEquals(ToolError.CODE_NOT_FOUND, forbidden.error().code());
        assertEquals(forbidden.error(), missing.error());
        verify(check, never()).render(any(), any());
    }

    @Test
    void aSiteThatSwitchedTheCheckOff_isRefusedBeforeAnyRender() throws RepositoryException {
        features.when(() -> SiteFeatures.isEnabled("/sites/digitall", LinkAuditTool.NAME)).thenReturn(false);

        ToolResult result = new LinkAuditTool(check).execute(input(PAGE, "en"), ctx);

        assertEquals(ToolError.CODE_UNAVAILABLE, result.error().code());
        verify(check, never()).render(any(), any());
    }

    @Test
    void aPathWithNoNode_andANodeThatJahiaCannotRender_areReportedApart() throws RepositoryException {
        when(check.render(session, PAGE)).thenReturn(new HtmlCheck.NotFound(PAGE));
        ToolResult missing = new LinkAuditTool(check).execute(input(PAGE, "en"), ctx);
        when(check.render(session, PAGE)).thenReturn(new HtmlCheck.RenderFailed(PAGE, "no template"));
        ToolResult failed = new LinkAuditTool(check).execute(input(PAGE, "en"), ctx);

        assertEquals(ToolError.CODE_NOT_FOUND, missing.error().code());
        assertTrue(missing.error().message().contains(PAGE));
        assertEquals(ToolError.CODE_UNAVAILABLE, failed.error().code());
        verify(check, never()).externalLinks(any());
    }

    @Test
    void aRepositoryError_isAnInternalError() throws RepositoryException {
        when(session.nodeExists("/sites/digitall")).thenThrow(new RepositoryException("down"));

        ToolResult result = new LinkAuditTool(check).execute(input(PAGE, "en"), ctx);

        assertEquals(ToolError.CODE_INTERNAL, result.error().code());
        assertEquals(List.of(Map.of("ok", false, "path", PAGE)), ctx.events);
    }

    @Test
    void reportsTheInternalAndTheExternalLinks_inTheLanguageAsked() throws RepositoryException {
        HtmlCheck.Rendered rendered = rendered();
        when(check.render(session, PAGE)).thenReturn(rendered);
        when(check.internalLinks(rendered, session)).thenReturn(new LinkCheck.InternalLinks(3, 1,
                List.of(new LinkCheck.BrokenPath("/sites/digitall/home/gone", "missing"))));
        when(check.externalLinks(rendered)).thenReturn(new LinkCheck.ExternalLinks(4, 0, 1,
                List.of(new LinkCheck.UrlStatus("https://a.example/x", 404)), List.of(), List.of(), List.of("http://10.0.0.1/")));

        ToolResult result = new LinkAuditTool(check).execute(input(PAGE, "fr_FR"), ctx);

        assertTrue(result.isOk());
        assertEquals(Locale.FRANCE, ctx.locale);
        JsonNode out = result.payload();
        assertEquals(PAGE, out.path("path").asText());
        assertEquals("jnt:page", out.path("primaryType").asText());
        assertEquals("page", out.path("scope").asText());
        assertEquals("fr_FR", out.path("locale").asText());
        assertEquals("default", out.path("workspace").asText());
        assertEquals(Map.of("checked", 3, "notCheckedVanityLinks", 1,
                        "broken", List.of(Map.of("path", "/sites/digitall/home/gone", "reason", "missing"))),
                MAPPER.convertValue(out.path("internal"), Map.class));
        assertEquals(Map.of("found", 4, "broken", List.of(Map.of("url", "https://a.example/x", "status", 404)),
                        "notVerified", List.of(), "unreachable", List.of(), "blocked", List.of("http://10.0.0.1/"), "ok", 1),
                MAPPER.convertValue(out.path("external"), Map.class));
        assertEquals(List.of(Map.of("ok", true, "path", PAGE)), ctx.events);
    }

    @Test
    void theExternalLinksAreCalledOutsideTheSessionOfTheUser() throws RepositoryException {
        HtmlCheck.Rendered rendered = rendered();
        when(check.render(session, PAGE)).thenReturn(rendered);
        when(check.internalLinks(rendered, session)).thenReturn(new LinkCheck.InternalLinks(0, 0, List.of()));
        when(check.externalLinks(rendered)).thenAnswer(call -> {
            assertFalse(ctx.inSession, "the network is never waited on inside a session");
            return new LinkCheck.ExternalLinks(0, 0, 0, List.of(), List.of(), List.of(), List.of());
        });

        assertTrue(new LinkAuditTool(check).execute(input(PAGE, "en"), ctx).isOk());
        verify(check).externalLinks(rendered);
    }

    @Test
    void namesTheLinksAboveTheLimitOnlyWhenThereAreSome() {
        JsonNode under = LinkAuditTool.external(new LinkCheck.ExternalLinks(2, 0, 2, List.of(), List.of(), List.of(), List.of()));
        JsonNode over = LinkAuditTool.external(new LinkCheck.ExternalLinks(105, 5, 1, List.of(),
                List.of(new LinkCheck.UrlStatus("https://b.example", 403)),
                List.of(new LinkCheck.UrlStatus("https://c.example", 0)), List.of()));

        assertFalse(under.has("skippedAboveLimit"));
        assertEquals(5, over.path("skippedAboveLimit").asInt());
        assertEquals(403, over.path("notVerified").get(0).path("status").asInt());
        assertEquals("https://c.example", over.path("unreachable").get(0).path("url").asText());
    }

    /** A tool context that runs the callback in the session given, and records the events and the session state. */
    private static final class Context implements ToolContext {
        private final JCRSessionWrapper session;
        final List<Map<String, Object>> events = new ArrayList<>();
        int sessions;
        boolean inSession;
        Locale locale;

        Context(JCRSessionWrapper session) {
            this.session = session;
        }

        @Override
        public String username() {
            return "editor";
        }

        @Override
        public String workspace() {
            return "default";
        }

        @Override
        public Locale locale() {
            return Locale.ENGLISH;
        }

        @Override
        public Optional<String> conversationId() {
            return Optional.empty();
        }

        @Override
        public Audit audit() {
            return (event, details) -> {
                assertEquals(LinkAuditTool.NAME, event);
                events.add(details);
            };
        }

        @Override
        public Optional<HttpServletRequest> request() {
            return Optional.empty();
        }

        @Override
        public Optional<HttpServletResponse> response() {
            return Optional.empty();
        }

        @Override
        public <T> T withUserSession(JcrCallback<T> callback) throws RepositoryException {
            return withUserSession(Locale.ENGLISH, callback);
        }

        @Override
        public <T> T withUserSession(Locale sessionLocale, JcrCallback<T> callback) throws RepositoryException {
            sessions++;
            locale = sessionLocale;
            inSession = true;
            try {
                return callback.doInJcr(session);
            } finally {
                inSession = false;
            }
        }
    }
}
