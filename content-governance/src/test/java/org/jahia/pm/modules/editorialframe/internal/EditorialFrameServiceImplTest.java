/*
 * Copyright (C) 2026 - present Jahia Solutions Group SA. Licensed under the MIT License.
 */
package org.jahia.pm.modules.editorialframe.internal;

import org.jahia.community.contentgovernance.check.CheckRegistry;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.rules.ContentRule;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.rules.RuleValues;
import org.jahia.pm.modules.editorialframe.api.Frame;
import org.jahia.pm.modules.editorialframe.api.GlossaryTerm;
import org.jahia.pm.modules.editorialframe.api.RuleViolation;
import org.jahia.pm.modules.editorialframe.api.WritingRule;
import org.jahia.services.content.JCRTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.jcr.RepositoryException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

class EditorialFrameServiceImplTest {

    private static final String GLOSSARY = "/sites/acme/contents/glossary";
    private static final String LEGAL = "/sites/acme/contents/compliance-glossaries/legal";

    /** The mention that a whole French document of the site must hold. */
    private static final WritingRule RISK = new WritingRule("legal.risk", WritingRule.Kind.MANDATORY, "Capital at risk",
            WritingRule.MatchMode.TERM, null, "fr", WritingRule.Severity.BLOCKING, "The regulator asks for it.", "site",
            null, null, null, null, null, null, null, null, null, LEGAL);
    /** A rule that translates "access token" into French, and the glossary term that the frame reads from it. */
    private static final WritingRule TOKEN_RULE = new WritingRule("glossary.token", WritingRule.Kind.REPLACE, "access token",
            WritingRule.MatchMode.TERM, "jeton d'accès", "fr", WritingRule.Severity.WARNING, null, "site", null, null, null,
            null, null, null, null, null, "en", GLOSSARY);
    private static final GlossaryTerm TOKEN = new GlossaryTerm("glossary.token", "access token", "en", "jeton d'accès", "fr",
            null, "site");
    private static final GlossaryTerm TOKEN_DE = new GlossaryTerm("glossary.token-de", "access token", "en", "Zugriffstoken",
            "de", null, "site");

    private MockedStatic<JCRTemplate> templates;
    private JCRTemplate template;

    @BeforeEach
    void mockTheRepository() {
        template = mock(JCRTemplate.class);
        templates = mockStatic(JCRTemplate.class);
        templates.when(JCRTemplate::getInstance).thenReturn(template);
    }

    @AfterEach
    void closeTemplates() {
        templates.close();
    }

    /** The frame that the live workspace holds, and the rules of the site that the check registry applies. */
    private void siteHolds(Frame frame, ContentRule... rules) throws RepositoryException {
        doReturn(frame).when(template).doExecuteWithSystemSessionAsUser(isNull(), eq("live"), isNull(), any());
        ContentRules site = ContentRules.base();
        for (ContentRule rule : rules) {
            site = site.with(rule);
        }
        doReturn(site).when(template).doExecuteWithSystemSessionAsUser(any(), eq("default"), any(), any());
    }

    private static ContentRule authToken() {
        return RuleValues.toRule(Map.of(RuleValues.RULE_ID, "compliance.auth-token", RuleValues.KIND, "replace",
                RuleValues.PATTERN, "jeton d'authentification", RuleValues.REPLACEMENT, "jeton d'accès",
                RuleValues.RULE_LANGUAGE, "fr")).inFolder(LEGAL);
    }

    @Test
    void aFindingOfARegisteredCheck_isAViolationWithTheRuleOfTheSite() {
        ContentRule rule = RuleValues.toRule(Map.of(RuleValues.RULE_ID, "acme.erpPrice", RuleValues.EVALUATOR, "acme.erpPrice",
                RuleValues.BLOCKING, true, RuleValues.ADVICE, "Insert the product."));

        RuleViolation violation = EditorialFrameServiceImpl.violation(rule, Finding.of(rule, "12.50 EUR", "costs 12.50 EUR today"),
                "en");

        assertEquals(new RuleViolation("acme.erpPrice", WritingRule.Kind.FORBIDDEN, WritingRule.Severity.BLOCKING, null,
                "12.50 EUR", null, "Insert the product.", "costs 12.50 EUR today"), violation);
    }

    @Test
    void aTermFinding_givesTheTermAndTheReplacementThatTheCheckFound_andTheAdviceInTheLanguage() {
        ContentRule rule = RuleValues.toRule(Map.of(RuleValues.RULE_ID, "glossary.frodo", RuleValues.EVALUATOR, "pattern",
                RuleValues.KIND, "replace", RuleValues.PATTERN, "Frodo", RuleValues.REPLACEMENT, "Frodon",
                RuleValues.ADVICE, "Write the name of the site.",
                RuleValues.TRANSLATIONS, Map.of("es", Map.of(RuleValues.ADVICE, "Escriba el nombre del sitio."))));
        // The form of another language that a Spanish text holds, with the Spanish form to write
        Finding found = new Finding("glossary.frodo", "moderate", "Frodon", "Frodon llega", null,
                Map.of(Finding.START, 0, Finding.END, 6, Finding.TERM, "Frodon", Finding.REPLACEMENT, "Frodo"));

        RuleViolation violation = EditorialFrameServiceImpl.violation(rule, found, "es");

        assertEquals(new RuleViolation("glossary.frodo", WritingRule.Kind.REPLACE, WritingRule.Severity.WARNING, "Frodon",
                "Frodon", "Frodo", "Escriba el nombre del sitio.", "Frodon llega"), violation);
    }

    @Test
    void aRuleOfAnUnknownKind_isAForbiddenTerm_andARuleWithNoFoundReplacementGivesItsOwn() {
        ContentRule rule = RuleValues.toRule(Map.of(RuleValues.RULE_ID, "acme.tone", RuleValues.KIND, "tone",
                RuleValues.REPLACEMENT, "the product")).inFolder(LEGAL);

        RuleViolation violation = EditorialFrameServiceImpl.violation(rule, Finding.of(rule, "stuff"), "en");

        assertEquals(WritingRule.Kind.FORBIDDEN, violation.kind());
        assertEquals("the product", violation.replacement());
        assertEquals(LEGAL, violation.folder());
    }

    @Test
    void theFrameIsReadWithASystemSessionOfTheLiveWorkspace() throws RepositoryException {
        Frame frame = new Frame("acme", "en", List.of(RISK), List.of(), "abc");
        siteHolds(frame);

        assertEquals(frame, new EditorialFrameServiceImpl(null).getFrame("acme", "en"));
        verify(template).doExecuteWithSystemSessionAsUser(isNull(), eq("live"), isNull(), any());
    }

    @Test
    void aFrameThatCannotBeReadIsEmpty_neverAnError() throws RepositoryException {
        doThrow(new RepositoryException("down")).when(template).doExecuteWithSystemSessionAsUser(isNull(), eq("live"),
                isNull(), any());

        assertEquals(new Frame("acme", "fr", List.of(), List.of(), null),
                new EditorialFrameServiceImpl(null).getFrame("acme", "fr"));

        // An invalid site key is refused by the reader: the service answers with an empty frame too
        doThrow(new IllegalArgumentException("Invalid site key")).when(template).doExecuteWithSystemSessionAsUser(isNull(),
                eq("live"), isNull(), any());
        assertTrue(new EditorialFrameServiceImpl(null).getFrame("../x", "fr").isEmpty());
    }

    @Test
    void aTextIsCheckedByTheRegisteredChecks_andAWholeDocumentAlsoForItsMandatoryMentions() throws RepositoryException {
        siteHolds(new Frame("acme", "fr", List.of(RISK, TOKEN_RULE), List.of(TOKEN), "abc"), authToken());
        EditorialFrameServiceImpl frames = new EditorialFrameServiceImpl(new CheckRegistry());
        String text = "<p>Créez un jeton d'authentification.</p>";

        List<RuleViolation> field = frames.check("acme", "fr", text, false);
        List<RuleViolation> document = frames.check("acme", "fr", text, true);

        assertEquals(List.of("compliance.auth-token"), field.stream().map(RuleViolation::ruleId).toList());
        assertEquals("jeton d'authentification", field.get(0).match());
        assertEquals("jeton d'accès", field.get(0).replacement());
        assertEquals(LEGAL, field.get(0).folder());
        // A field is never a whole document: only the document lacks the mandatory mention
        assertEquals(List.of("compliance.auth-token", "legal.risk"), document.stream().map(RuleViolation::ruleId).toList());
        assertEquals(WritingRule.Kind.MANDATORY, document.get(1).kind());
    }

    @Test
    void noRegistryNoSiteOrNoText_runsNoRegisteredCheck() throws RepositoryException {
        siteHolds(new Frame("acme", "fr", List.of(), List.of(), null), authToken());
        String text = "Un jeton d'authentification.";

        assertTrue(new EditorialFrameServiceImpl(null).check("acme", "fr", text, false).isEmpty());
        assertTrue(new EditorialFrameServiceImpl(new CheckRegistry()).check(null, "fr", text, false).isEmpty());
        assertTrue(new EditorialFrameServiceImpl(new CheckRegistry()).check("acme", "fr", null, false).isEmpty());
    }

    @Test
    void theGlossaryOfALanguagePair_keepsTheTermsOfThatPair() throws RepositoryException {
        siteHolds(new Frame("acme", "fr", List.of(), List.of(TOKEN, TOKEN_DE), null));
        EditorialFrameServiceImpl frames = new EditorialFrameServiceImpl(null);

        assertEquals(List.of(TOKEN), frames.glossary("acme", "en", "fr"));
        assertEquals(List.of(TOKEN), frames.glossary("acme", null, "fr"),
                "a term of any language that translates into French");
        assertEquals(List.of(), frames.glossary("acme", "de", "fr"));
        assertEquals(List.of(), frames.glossary("acme", "en", null), "no translation language, no glossary");
    }

    @Test
    void aTranslationThatLacksTheRenderingOfATerm_isReportedInTheFolderOfItsRule() throws RepositoryException {
        siteHolds(new Frame("acme", "fr", List.of(TOKEN_RULE), List.of(TOKEN), "abc"));

        List<RuleViolation> violations = new EditorialFrameServiceImpl(new CheckRegistry()).checkTranslation("acme", "en",
                "Create an access token.", "fr", "Créez une clé.", false);

        assertEquals(1, violations.size());
        RuleViolation missing = violations.get(0);
        assertEquals("glossary.token", missing.ruleId());
        assertEquals(WritingRule.Kind.GLOSSARY, missing.kind());
        assertEquals("jeton d'accès", missing.replacement());
        assertEquals(null, missing.match());
        assertEquals(GLOSSARY, missing.folder());
    }

    @Test
    void aRenderingThatARuleAlreadyProposes_isNotReportedMissingToo() throws RepositoryException {
        siteHolds(new Frame("acme", "fr", List.of(RISK, TOKEN_RULE), List.of(TOKEN), "abc"), authToken());

        List<RuleViolation> violations = new EditorialFrameServiceImpl(new CheckRegistry()).checkTranslation("acme", "en",
                "Create an access token.", "fr", "Créez un jeton d'authentification.", true);

        // The rule of the site proposes "jeton d'accès" for the wrong term: the glossary does not ask for it again.
        // The translation of a whole document still needs the mandatory mention.
        assertEquals(List.of("compliance.auth-token", "legal.risk"), violations.stream().map(RuleViolation::ruleId).toList());
    }
}
