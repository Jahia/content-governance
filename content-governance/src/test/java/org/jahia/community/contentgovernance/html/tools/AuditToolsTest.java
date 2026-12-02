/*
 * Copyright (C) 2026 - present Jahia Solutions Group SA. Licensed under the MIT License.
 */
package org.jahia.community.contentgovernance.html.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.html.rules.Scope;
import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.jahia.modules.mcp.spi.tool.ToolContext;
import org.jahia.modules.mcp.spi.tool.ToolError;
import org.jahia.modules.mcp.spi.tool.ToolResult;
import org.jahia.modules.mcp.spi.tool.ToolSafety;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.jcr.RepositoryException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuditToolsTest {

    private static final String PAGE = "/sites/digitall/home";

    /** A context whose user session is the session given, in the locale that the tool asks for. */
    private static ToolContext context(JCRSessionWrapper session, List<Locale> locales) throws RepositoryException {
        ToolContext ctx = mock(ToolContext.class);
        when(ctx.workspace()).thenReturn("default");
        when(ctx.audit()).thenReturn((event, details) -> { });
        when(ctx.withUserSession(any(Locale.class), any())).thenAnswer(call -> {
            locales.add(call.getArgument(0));
            return call.<ToolContext.JcrCallback<?>>getArgument(1).doInJcr(session);
        });
        return ctx;
    }

    /** A session in which the site digitall exists, and the user may open jContent on it when {@code access}. */
    private static JCRSessionWrapper session(boolean access) throws RepositoryException {
        JCRSessionWrapper session = mock(JCRSessionWrapper.class);
        JCRNodeWrapper site = mock(JCRNodeWrapper.class);
        when(session.nodeExists("/sites/digitall")).thenReturn(true);
        when(session.getNode("/sites/digitall")).thenReturn(site);
        when(site.hasPermission("jContentAccess")).thenReturn(access);
        return session;
    }

    private static JsonNode request(String locale) {
        return MAPPER.createObjectNode().put("path", PAGE).put("locale", locale);
    }

    @Test
    void declaresAReadOnlyAccessibilityTool() {
        AccessibilityAuditTool tool = new AccessibilityAuditTool(mock(HtmlCheck.class));

        assertEquals("audit.accessibility", tool.name());
        assertEquals(ToolSafety.READ_ONLY, tool.safety());
        assertTrue(tool.tags().contains("reads-ugc"));
        assertEquals("^/sites/", tool.inputSchema().path("properties").path("path").path("pattern").asText());
        assertTrue(tool.description().contains("Colour contrast"));
    }

    @Test
    void readsAPathAndALanguageTrimmed_andRefusesAValueThatIsNoText() throws Exception {
        AuditTools.Request request = AuditTools.read(input("{\"path\":\" /sites/digitall/home \",\"locale\":\" en \"}"));
        assertEquals(new AuditTools.Request("/sites/digitall/home", "digitall", "en"), request);
        assertNull(AuditTools.read(input("{\"path\":42,\"locale\":\"en\"}")));
        assertNull(AuditTools.read(input("{\"path\":\"/sites/digitall/home\",\"locale\":\"  \"}")));
        assertNull(AuditTools.read(input("{\"path\":\"/sites/a$b/home\",\"locale\":\"en\"}")));
        assertNull(AuditTools.read(null));
    }

    @Test
    void theAccessibilityCheckNeedsJContentAccess_andTheCheckSwitchedOnForTheSite() throws Exception {
        HtmlCheck check = mock(HtmlCheck.class);
        try (MockedStatic<SiteFeatures> features = mockStatic(SiteFeatures.class)) {
            features.when(() -> SiteFeatures.isEnabled("/sites/digitall", "audit.accessibility")).thenReturn(false);

            ToolResult forbidden = new AccessibilityAuditTool(check).execute(request("en"),
                    context(session(false), new ArrayList<>()));
            ToolResult off = new AccessibilityAuditTool(check).execute(request("en"),
                    context(session(true), new ArrayList<>()));

            assertEquals(ToolError.CODE_NOT_FOUND, forbidden.error().code());
            assertEquals(ToolError.CODE_UNAVAILABLE, off.error().code());
            assertTrue(off.error().message().contains("audit.accessibility"));
            // The site gate is never asked for a user who may not open the site
            features.verify(() -> SiteFeatures.isEnabled(any(), any()));
        }
        verify(check, never()).render(any(), any());
    }

    @Test
    void theAccessibilityCheckReportsTheFindingsOfTheRender_inTheLanguageAsked() throws Exception {
        JCRSessionWrapper session = session(true);
        HtmlCheck check = mock(HtmlCheck.class);
        HtmlCheck.Rendered rendered = new HtmlCheck.Rendered(PAGE, "jnt:page", Scope.PAGE, Jsoup.parse(""), Set.of("localhost"),
                Map.of());
        when(check.render(session, PAGE)).thenReturn(rendered);
        when(check.findings(eq(rendered), any(Locale.class))).thenReturn(List.of(
                new Finding("html.imageAltMissing", "critical", "<img src=\"a.png\">", null)));
        List<Locale> locales = new ArrayList<>();

        ToolResult result;
        try (MockedStatic<SiteFeatures> features = mockStatic(SiteFeatures.class)) {
            features.when(() -> SiteFeatures.isEnabled("/sites/digitall", "audit.accessibility")).thenReturn(true);
            result = new AccessibilityAuditTool(check).execute(request("de_CH"), context(session, locales));
        }

        assertTrue(result.isOk());
        assertEquals(List.of(new Locale("de", "CH")), locales);
        verify(check).findings(rendered, new Locale("de", "CH"));
        assertEquals(1, result.payload().path("findingCount").asInt());
        assertEquals("de_CH", result.payload().path("locale").asText());
        assertEquals("default", result.payload().path("workspace").asText());
    }

    @Test
    void theAccessibilityCheckReportsAFailedRenderAndARepositoryError() throws Exception {
        JCRSessionWrapper session = session(true);
        HtmlCheck check = mock(HtmlCheck.class);
        when(check.render(session, PAGE)).thenReturn(new HtmlCheck.RenderFailed(PAGE, "no template"));

        try (MockedStatic<SiteFeatures> features = mockStatic(SiteFeatures.class)) {
            features.when(() -> SiteFeatures.isEnabled("/sites/digitall", "audit.accessibility")).thenReturn(true);
            ToolResult failed = new AccessibilityAuditTool(check).execute(request("en"), context(session, new ArrayList<>()));
            assertEquals(ToolError.CODE_UNAVAILABLE, failed.error().code());
            assertTrue(failed.error().message().contains(PAGE));

            when(check.render(session, PAGE)).thenThrow(new RepositoryException("down"));
            ToolResult broken = new AccessibilityAuditTool(check).execute(request("en"), context(session, new ArrayList<>()));
            assertEquals(ToolError.CODE_INTERNAL, broken.error().code());
            assertFalse(broken.isOk());
        }
        verify(check, never()).findings(any(HtmlCheck.Rendered.class), any(Locale.class));
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode input(String json) throws Exception {
        return MAPPER.readTree(json);
    }

    @Test
    void readsAPathUnderASiteAndALanguage() throws Exception {
        AuditTools.Request request = AuditTools.read(input("{\"path\":\"/sites/digitall/home/about\",\"locale\":\"fr_FR\"}"));
        assertNotNull(request);
        assertEquals("digitall", request.siteKey());
        assertEquals("/sites/digitall/home/about", request.path());
    }

    @Test
    void refusesAPathOutsideASiteAndAnInvalidLanguage() throws Exception {
        assertNull(AuditTools.read(input("{\"path\":\"/modules/content-governance\",\"locale\":\"en\"}")));
        assertNull(AuditTools.read(input("{\"path\":\"/sites/digitall/../systemsite\",\"locale\":\"en\"}")));
        assertNull(AuditTools.read(input("{\"path\":\"/sites/digitall/home\",\"locale\":\"en'><x\"}")));
        assertNull(AuditTools.read(input("{\"path\":\"/sites/digitall/home\"}")));
    }

    @Test
    void answersAnInvalidInputWithoutASessionAndRecordsTheCall() throws Exception {
        HtmlCheck check = mock(HtmlCheck.class);
        ToolContext ctx = mock(ToolContext.class);
        List<String> events = new ArrayList<>();
        when(ctx.audit()).thenReturn((event, details) -> events.add(event));

        ToolResult result = new AccessibilityAuditTool(check).execute(input("{\"path\":\"/x\",\"locale\":\"en\"}"), ctx);

        assertEquals(ToolError.CODE_VALIDATION, result.error().code());
        assertEquals(List.of("audit.accessibility"), events);
        verifyNoInteractions(check);
    }

    @Test
    void reportsEachFindingWithItsRuleCriterionAndScope() throws Exception {
        HtmlCheck.Rendered rendered = new HtmlCheck.Rendered("/sites/digitall/home", "jnt:page", Scope.PAGE,
                Jsoup.parse(""), Set.of("localhost"), Map.of());
        AuditTools.Request request = new AuditTools.Request("/sites/digitall/home", "digitall", "en");

        JsonNode report = AccessibilityAuditTool.report(rendered, request, "default", List.of(
                new Finding("html.imageAltMissing", "critical", "<img src=\"a.png\">", null),
                new Finding("html.imageAltMissing", "critical", "<img src=\"b.png\">", null),
                new Finding("html.headingH1Missing", "moderate", "<h2>", null, null,
                        Map.of(Finding.WCAG, "1.3.1", Finding.SCOPE, "page")),
                new Finding("acme.erpPrice", "serious", "12.50 EUR", null)));

        assertEquals("page", report.path("scope").asText());
        assertEquals(4, report.path("findingCount").asInt());
        JsonNode first = report.path("findings").get(0);
        assertEquals(Map.of("rule", "html.imageAltMissing", "severity", "critical", "wcag", "1.1.1", "scope", "item",
                        "element", "<img src=\"a.png\">"),
                MAPPER.convertValue(first, Map.class));
        assertEquals(2, report.path("countByRule").path("html.imageAltMissing").asInt());
        assertEquals(Map.of("rule", "html.headingH1Missing", "severity", "moderate", "wcag", "1.3.1", "scope", "page",
                        "element", "<h2>"),
                MAPPER.convertValue(report.path("findings").get(2), Map.class),
                "a check of another module gives the criterion and the scope in the values of its finding");
        assertEquals(Map.of("rule", "acme.erpPrice", "severity", "serious", "element", "12.50 EUR"),
                MAPPER.convertValue(report.path("findings").get(3), Map.class), "a rule of another module has no criterion");
    }
}
