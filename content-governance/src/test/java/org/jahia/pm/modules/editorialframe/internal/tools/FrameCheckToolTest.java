/*
 * Copyright (C) 2026 - present Jahia Solutions Group SA. Licensed under the MIT License.
 */
package org.jahia.pm.modules.editorialframe.internal.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.html.HtmlCheck;
import org.jahia.community.contentgovernance.html.rules.Scope;
import org.jahia.modules.mcp.spi.tool.ToolContext;
import org.jahia.modules.mcp.spi.tool.ToolError;
import org.jahia.modules.mcp.spi.tool.ToolResult;
import org.jahia.modules.mcp.spi.tool.ToolSafety;
import org.jahia.pm.modules.editorialframe.api.EditorialFrameService;
import org.jahia.pm.modules.editorialframe.api.Frame;
import org.jahia.pm.modules.editorialframe.api.GlossaryTerm;
import org.jahia.pm.modules.editorialframe.api.RuleViolation;
import org.jahia.pm.modules.editorialframe.api.WritingRule.Kind;
import org.jahia.pm.modules.editorialframe.api.WritingRule.Severity;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import javax.jcr.RepositoryException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FrameCheckToolTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void aMissingMandatoryMentionComesAsMissingAndNotAsAMatch() {
        Frames frames = new Frames(List.of(
                new RuleViolation("r1", Kind.MANDATORY, Severity.BLOCKING, "Capital at risk", null, null,
                        "The regulator asks for it.", null),
                new RuleViolation("r2", Kind.FORBIDDEN, Severity.WARNING, "robust", "Robust", null, null,
                        "A Robust platform")));

        JsonNode violations = new FrameCheckTool(frames).execute(input(true), new Context()).payload().path("violations");

        assertEquals(List.of(true), frames.documents);
        assertEquals("Capital at risk", violations.get(0).path("missing").asText());
        assertFalse(violations.get(0).has("match"), "A missing mention has no match");
        assertEquals("Robust", violations.get(1).path("match").asText());
        assertFalse(violations.get(1).has("missing"));
    }

    @Test
    void eachViolationNamesItsRuleAndTheFolderOfTheRule() {
        Frames frames = new Frames(List.of(new RuleViolation("compliance.guaranteed", Kind.FORBIDDEN, Severity.WARNING,
                "guaranteed", "Guaranteed", null, null, "Guaranteed results", "/sites/digitall/contents/legal")));

        JsonNode violation = new FrameCheckTool(frames).execute(input(null), new Context()).payload().path("violations").get(0);

        assertEquals("compliance.guaranteed", violation.path("ruleId").asText());
        assertEquals("/sites/digitall/contents/legal", violation.path("folder").asText());
    }

    @Test
    void aTextIsOneFieldUnlessTheCallSaysItIsAWholePage() {
        Frames frames = new Frames(List.of());

        ToolResult result = new FrameCheckTool(frames).execute(input(null), new Context());

        assertTrue(result.payload().path("ok").asBoolean());
        assertEquals(List.of(false), frames.documents);
    }

    @Test
    void aTranslationIsCheckedAgainstTheGlossaryAndAMissingRenderingComesAsMissing() {
        Frames frames = new Frames(List.of(new RuleViolation("t1", Kind.GLOSSARY, Severity.WARNING, "access token", null,
                "jeton d'accès", null, "Create an access token.")));
        var input = MAPPER.createObjectNode().put("siteKey", "digitall").put("locale", "fr")
                .put("text", "Créez un jeton d'authentification.").put("sourceText", "Create an access token.")
                .put("sourceLocale", "en");

        JsonNode violations = new FrameCheckTool(frames).execute(input, new Context()).payload().path("violations");

        assertEquals(List.of("en>fr"), frames.translations);
        assertEquals("glossary", violations.get(0).path("kind").asText());
        assertEquals("jeton d'accès", violations.get(0).path("missing").asText());
        assertFalse(violations.get(0).has("match"));
    }

    @Test
    void aForbiddenTranslationComesAsAMatchWithTheRenderingToWrite() {
        Frames frames = new Frames(List.of(new RuleViolation("t5", Kind.GLOSSARY, Severity.WARNING, "access token",
                "jeton d'authentification", "jeton d'accès", null, "Créez un jeton d'authentification.")));
        var input = MAPPER.createObjectNode().put("siteKey", "digitall").put("locale", "fr")
                .put("text", "Créez un jeton d'authentification.").put("sourceText", "Create an access token.")
                .put("sourceLocale", "en");

        JsonNode violation = new FrameCheckTool(frames).execute(input, new Context()).payload().path("violations").get(0);

        assertEquals("glossary", violation.path("kind").asText());
        assertEquals("jeton d'authentification", violation.path("match").asText());
        assertEquals("jeton d'accès", violation.path("replacement").asText());
        assertFalse(violation.has("missing"));
    }

    @Test
    void aPathOutsideTheSiteIsRefusedBeforeAnyRender() {
        var input = MAPPER.createObjectNode().put("siteKey", "digitall").put("locale", "en")
                .put("path", "/sites/other/home");

        ToolResult result = new FrameCheckTool(new Frames(List.of())).execute(input, new Context());

        assertFalse(result.isOk());
    }

    @Test
    void aPathThatClimbsOutOfTheSiteIsRefusedBeforeAnyRender() {
        var input = MAPPER.createObjectNode().put("siteKey", "digitall").put("locale", "en")
                .put("path", "/sites/digitall/../other/home");

        ToolResult result = new FrameCheckTool(new Frames(List.of())).execute(input, new Context());

        assertFalse(result.isOk());
    }

    @Test
    void thePageModeGivesEachFindingOfTheServiceUnderItsRule() {
        JsonNode result = FrameCheckTool.findings("/sites/digitall/home", List.of(
                new Finding("html.imageAltMissing", "critical", "<img src=\"a.png\">", null),
                new Finding("links.broken", "critical", "/sites/digitall/gone", "missing")));

        assertEquals("/sites/digitall/home", result.path("path").asText());
        assertFalse(result.path("ok").asBoolean());
        assertEquals("html.imageAltMissing", result.path("findings").get(0).path("rule").asText());
        assertEquals("critical", result.path("findings").get(0).path("severity").asText());
        assertFalse(result.path("findings").get(0).has("context"));
        assertEquals("missing", result.path("findings").get(1).path("context").asText());
    }

    @Test
    void theSchemaSaysWhatAWholePageIs() {
        String document = new FrameCheckTool(new Frames(List.of())).inputSchema()
                .path("properties").path("document").path("description").asText();
        assertTrue(document.contains("content item shown as its own page"));
        assertTrue(document.contains("teaser"));
    }

    @Test
    void declaresAReadOnlyTool() {
        FrameCheckTool tool = new FrameCheckTool(new Frames(List.of()));

        assertEquals("frame.check", tool.name());
        assertEquals(ToolSafety.READ_ONLY, tool.safety());
        assertEquals(Set.of("read-only", "frame"), tool.tags());
        assertFalse(tool.description().isBlank());
    }

    @Test
    void aSiteKeyThatIsMissingOrInvalid_isRefusedBeforeAnySession() {
        SessionContext ctx = new SessionContext(site(true));

        ToolResult missing = new FrameCheckTool(new Frames(List.of())).execute(MAPPER.createObjectNode().put("text", "x"), ctx);
        ToolResult invalid = new FrameCheckTool(new Frames(List.of())).execute(
                MAPPER.createObjectNode().put("siteKey", "../other").put("text", "x"), ctx);
        ToolResult number = new FrameCheckTool(new Frames(List.of())).execute(
                MAPPER.createObjectNode().put("siteKey", 42).put("text", "x"), ctx);

        assertEquals(ToolError.CODE_VALIDATION, missing.error().code());
        assertEquals(ToolError.CODE_VALIDATION, invalid.error().code());
        assertEquals(ToolError.CODE_VALIDATION, number.error().code());
        assertTrue(ctx.locales.isEmpty());
    }

    @Test
    void aSiteThatTheUserCannotRead_andAMissingSite_getTheSameAnswer() throws RepositoryException {
        Frames frames = new Frames(List.of());
        ToolResult forbidden = new FrameCheckTool(frames).execute(input(null), new SessionContext(site(false)));
        JCRSessionWrapper none = mock(JCRSessionWrapper.class);
        ToolResult missing = new FrameCheckTool(frames).execute(input(null), new SessionContext(none));
        JCRSessionWrapper broken = mock(JCRSessionWrapper.class);
        when(broken.nodeExists("/sites/digitall")).thenThrow(new RepositoryException("down"));
        ToolResult error = new FrameCheckTool(frames).execute(input(null), new SessionContext(broken));

        assertEquals(ToolError.CODE_NOT_FOUND, forbidden.error().code());
        assertEquals(forbidden.error(), missing.error());
        assertEquals(ToolError.CODE_INTERNAL, error.error().code());
        assertTrue(frames.documents.isEmpty(), "no text is checked for a user who may not read the site");
    }

    @Test
    void aTextThatIsMissingOrTooLong_isRefused() {
        SessionContext ctx = new SessionContext(site(true));
        Frames frames = new Frames(List.of());

        ToolResult none = new FrameCheckTool(frames).execute(MAPPER.createObjectNode().put("siteKey", "digitall"), ctx);
        ToolResult tooLong = new FrameCheckTool(frames).execute(MAPPER.createObjectNode().put("siteKey", "digitall")
                .put("text", "a".repeat(FrameCheckTool.MAX_TEXT + 1)), ctx);
        ToolResult sourceTooLong = new FrameCheckTool(frames).execute(MAPPER.createObjectNode().put("siteKey", "digitall")
                .put("text", "a").put("sourceText", "a".repeat(FrameCheckTool.MAX_TEXT + 1)).put("sourceLocale", "en"), ctx);
        ToolResult longest = new FrameCheckTool(frames).execute(MAPPER.createObjectNode().put("siteKey", "digitall")
                .put("text", "a".repeat(FrameCheckTool.MAX_TEXT)), ctx);

        assertEquals(ToolError.CODE_VALIDATION, none.error().code());
        assertEquals(ToolError.CODE_VALIDATION, tooLong.error().code());
        assertEquals(ToolError.CODE_VALIDATION, sourceTooLong.error().code());
        assertTrue(longest.isOk());
    }

    @Test
    void aTextWithNoLanguageIsEnglish_andATranslationNeedsItsSourceLanguage() {
        Frames frames = new Frames(List.of());
        SessionContext ctx = new SessionContext(site(true));

        new FrameCheckTool(frames).execute(MAPPER.createObjectNode().put("siteKey", "digitall").put("text", "x"), ctx);
        // A source text with no source language is checked as a text of its own
        new FrameCheckTool(frames).execute(MAPPER.createObjectNode().put("siteKey", "digitall").put("locale", "fr")
                .put("text", "x").put("sourceText", "y"), ctx);

        assertEquals(List.of("en", "fr"), frames.languages);
        assertTrue(frames.translations.isEmpty());
        assertEquals(List.of(Map.of("siteKey", "digitall", "violations", 0), Map.of("siteKey", "digitall", "violations", 0)),
                ctx.events);
    }

    @Test
    void thePageModeRendersThePathAsTheUser_inTheLanguageAsked() throws RepositoryException {
        JCRSessionWrapper session = site(true);
        HtmlCheck pages = mock(HtmlCheck.class);
        HtmlCheck.Rendered rendered = new HtmlCheck.Rendered("/sites/digitall/home", "jnt:page", Scope.PAGE,
                Jsoup.parse(""), Set.of("localhost"), Map.of());
        when(pages.render(session, "/sites/digitall/home")).thenReturn(rendered);
        when(pages.findings(rendered, Locale.GERMAN)).thenReturn(List.of(
                new Finding("html.imageAltMissing", "critical", "<img>", null)));
        SessionContext ctx = new SessionContext(session);

        ToolResult result = new FrameCheckTool(new Frames(List.of()), pages).execute(MAPPER.createObjectNode()
                .put("siteKey", "digitall").put("locale", "de").put("path", "/sites/digitall/home"), ctx);

        assertTrue(result.isOk());
        assertEquals("html.imageAltMissing", result.payload().path("findings").get(0).path("rule").asText());
        assertEquals(Arrays.asList(null, Locale.GERMAN), ctx.locales, "the site is checked first, then the page rendered");
        assertEquals(Map.of("siteKey", "digitall", "path", "/sites/digitall/home", "ok", true), ctx.events.get(0));
    }

    @Test
    void thePageModeReportsAMissingNode_aFailedRender_andARepositoryError() throws RepositoryException {
        JCRSessionWrapper session = site(true);
        HtmlCheck pages = mock(HtmlCheck.class);
        when(pages.render(session, "/sites/digitall/gone")).thenReturn(new HtmlCheck.NotFound("/sites/digitall/gone"));
        when(pages.render(session, "/sites/digitall/broken"))
                .thenReturn(new HtmlCheck.RenderFailed("/sites/digitall/broken", "no template"));
        when(pages.render(session, "/sites/digitall/down")).thenThrow(new RepositoryException("down"));
        FrameCheckTool tool = new FrameCheckTool(new Frames(List.of()), pages);

        assertEquals(ToolError.CODE_NOT_FOUND, tool.execute(page("/sites/digitall/gone"), new SessionContext(session)).error().code());
        assertEquals(ToolError.CODE_UNAVAILABLE,
                tool.execute(page("/sites/digitall/broken"), new SessionContext(session)).error().code());
        SessionContext ctx = new SessionContext(session);
        assertEquals(ToolError.CODE_INTERNAL, tool.execute(page("/sites/digitall/down"), ctx).error().code());
        assertEquals(false, ctx.events.get(0).get("ok"));
    }

    @Test
    void thePageModeAcceptsTheSiteNodeItself_butNoSiteWhoseKeyStartsTheSame() throws RepositoryException {
        JCRSessionWrapper session = site(true);
        HtmlCheck pages = mock(HtmlCheck.class);
        when(pages.render(session, "/sites/digitall")).thenReturn(new HtmlCheck.NotFound("/sites/digitall"));
        FrameCheckTool tool = new FrameCheckTool(new Frames(List.of()), pages);

        assertEquals(ToolError.CODE_NOT_FOUND, tool.execute(page("/sites/digitall"), new SessionContext(session)).error().code());
        assertEquals(ToolError.CODE_VALIDATION,
                tool.execute(page("/sites/digitallother/home"), new SessionContext(session)).error().code());
        verify(pages, never()).render(session, "/sites/digitallother/home");
    }

    private static JsonNode page(String path) {
        return MAPPER.createObjectNode().put("siteKey", "digitall").put("path", path);
    }

    /** A session in which the site digitall exists, and the user may open jContent on it when {@code access}. */
    private static JCRSessionWrapper site(boolean access) {
        try {
            JCRSessionWrapper session = mock(JCRSessionWrapper.class);
            JCRNodeWrapper site = mock(JCRNodeWrapper.class);
            when(session.nodeExists("/sites/digitall")).thenReturn(true);
            when(session.getNode("/sites/digitall")).thenReturn(site);
            when(site.hasPermission("jContentAccess")).thenReturn(access);
            return session;
        } catch (RepositoryException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JsonNode input(Boolean document) {
        var input = MAPPER.createObjectNode().put("siteKey", "digitall").put("locale", "en")
                .put("text", "<p>A Robust platform.</p>");
        if (document != null) {
            input.put("document", document);
        }
        return input;
    }

    /** A frame service that returns fixed violations and records the document flag of each check. */
    private static final class Frames implements EditorialFrameService {
        final List<RuleViolation> violations;
        final List<Boolean> documents = new ArrayList<>();
        final List<String> translations = new ArrayList<>();
        final List<String> languages = new ArrayList<>();

        Frames(List<RuleViolation> violations) {
            this.violations = violations;
        }

        @Override
        public List<RuleViolation> check(String siteKey, String language, String text, boolean document) {
            documents.add(document);
            languages.add(language);
            return violations;
        }

        @Override
        public List<GlossaryTerm> glossary(String siteKey, String termLanguage, String translationLanguage) {
            return List.of();
        }

        @Override
        public List<RuleViolation> checkTranslation(String siteKey, String sourceLanguage, String sourceText,
                                                    String language, String text, boolean document) {
            translations.add(sourceLanguage + ">" + language);
            return violations;
        }

        @Override
        public Frame getFrame(String siteKey, String language) {
            throw new UnsupportedOperationException();
        }
    }

    /** A tool context of a user who may read the site. */
    private static final class Context implements ToolContext {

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
        @SuppressWarnings("unchecked")
        public <T> T withUserSession(JcrCallback<T> callback) {
            return (T) Boolean.TRUE;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T withUserSession(Locale locale, JcrCallback<T> callback) {
            return (T) Boolean.TRUE;
        }
    }

    /**
     * A tool context that runs each callback in the session given. It records the locale of each session (null for a
     * session in the locale of the user) and the details of each audit event.
     */
    private static final class SessionContext implements ToolContext {
        private final JCRSessionWrapper session;
        final List<Locale> locales = new ArrayList<>();
        final List<Map<String, Object>> events = new ArrayList<>();

        SessionContext(JCRSessionWrapper session) {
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
                assertEquals(FrameCheckTool.NAME, event);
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
            locales.add(null);
            return callback.doInJcr(session);
        }

        @Override
        public <T> T withUserSession(Locale locale, JcrCallback<T> callback) throws RepositoryException {
            locales.add(locale);
            return callback.doInJcr(session);
        }
    }
}
