/*
 * Copyright (C) 2026 - present Jahia Solutions Group SA. Licensed under the MIT License.
 */
package org.jahia.pm.modules.editorialframe.internal.frame;

import org.jahia.pm.modules.editorialframe.api.Frame;
import org.jahia.pm.modules.editorialframe.api.GlossaryTerm;
import org.jahia.pm.modules.editorialframe.api.WritingRule;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRPropertyWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRStoreProvider;
import org.jahia.services.content.JCRValueWrapper;
import org.jahia.services.content.JCRWorkspaceWrapper;
import org.jahia.services.content.QueryManagerWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.query.QueryResultAdapter;
import org.jahia.services.query.QueryResultWrapper;
import org.jahia.services.query.QueryResultWrapperImpl;
import org.jahia.services.query.QueryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import javax.jcr.query.QueryResult;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.mock;

/**
 * How the frame of a site is read from the live workspace: which rule nodes make a writing rule, which make a glossary
 * term, and the fingerprint that tells a reader when the frame changed.
 */
class FrameReaderTest {

    private static final String RULES = "/sites/acme/contents/rules";
    private static final String GROUP_RULES = "/sites/systemsite/contents/rules";
    private static final LocalDate TODAY = LocalDate.now();

    /** The rule nodes of each site, by site key, and whether each site exists. */
    private final Map<String, List<JCRNodeWrapper>> rules = new HashMap<>();
    private final List<String> statements = new ArrayList<>();
    private JCRSessionWrapper session;

    @BeforeEach
    void openTheLiveSession() {
        rules.put("systemsite", new ArrayList<>());
        rules.put("acme", new ArrayList<>());
        JCRSiteNode site = mock(JCRSiteNode.class, invocation -> "getDefaultLanguage".equals(invocation.getMethod().getName())
                ? "en" : RETURNS_DEFAULTS.answer(invocation));
        QueryManagerWrapper queryManager = mock(QueryManagerWrapper.class, invocation ->
                "createQuery".equals(invocation.getMethod().getName())
                        ? query(invocation.getArgument(0)) : RETURNS_DEFAULTS.answer(invocation));
        JCRWorkspaceWrapper workspace = mock(JCRWorkspaceWrapper.class, invocation ->
                "getQueryManager".equals(invocation.getMethod().getName()) ? queryManager : RETURNS_DEFAULTS.answer(invocation));
        session = mock(JCRSessionWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
            case "nodeExists" -> rules.containsKey(((String) invocation.getArgument(0)).substring("/sites/".length()));
            case "getNode" -> "/sites/acme".equals(invocation.getArgument(0)) ? site : null;
            case "getWorkspace" -> workspace;
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
    }

    /** A query of the rule nodes under one site: the result of Jahia, around a JCR result. */
    private QueryWrapper query(String statement) {
        statements.add(statement);
        String site = statement.substring(statement.indexOf("'/sites/") + "'/sites/".length(), statement.lastIndexOf('\''));
        List<JCRNodeWrapper> nodes = new ArrayList<>(rules.get(site));
        QueryResult found = mock(QueryResult.class, invocation -> switch (invocation.getMethod().getName()) {
            case "getSelectorNames" -> new String[0];
            case "getNodes" -> iterator(nodes);
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
        JCRStoreProvider provider = mock(JCRStoreProvider.class, invocation ->
                "getNodeWrapper".equals(invocation.getMethod().getName())
                        ? invocation.getArgument(0) : RETURNS_DEFAULTS.answer(invocation));
        QueryResultWrapper result = QueryResultWrapperImpl.wrap(List.of(new QueryResultAdapter(found, provider, session)),
                Long.MAX_VALUE);
        return mock(QueryWrapper.class, invocation ->
                "execute".equals(invocation.getMethod().getName()) ? result : RETURNS_DEFAULTS.answer(invocation));
    }

    /** Adds a rule node of the evaluator pattern, with its properties, in the folder of rules of the site. */
    private RuleNode rule(String site, String name, Object... properties) {
        RuleNode rule = new RuleNode((site.equals("acme") ? RULES : GROUP_RULES) + "/" + name);
        for (int i = 0; i < properties.length; i += 2) {
            rule.properties.put((String) properties[i], properties[i + 1]);
        }
        rules.get(site).add(rule.node);
        return rule;
    }

    @Test
    void refusesAnInvalidSiteKeyOrLanguage_beforeAnyQuery() {
        assertThrows(IllegalArgumentException.class, () -> FrameReader.read(session, "acme' or '1", "en"));
        assertThrows(IllegalArgumentException.class, () -> FrameReader.read(session, null, "en"));
        assertThrows(IllegalArgumentException.class, () -> FrameReader.read(session, "acme", "en/../x"));
        assertThrows(IllegalArgumentException.class, () -> FrameReader.read(session, "acme", "EN"));
        assertTrue(statements.isEmpty());
    }

    @Test
    void readsTheRulesOfTheGroupThenOfTheSite_eachInPathOrder() throws RepositoryException {
        rule("acme", "z-robust", "ruleId", "acme.robust", "pattern", "robust");
        rule("acme", "a-seamless", "ruleId", "acme.seamless", "pattern", "seamless", "kind", "replace",
                "replacement", "smooth", "blocking", true);
        rule("systemsite", "jahia", "ruleId", "group.jahia", "pattern", "JAHIA", "kind", "style");

        Frame frame = FrameReader.read(session, "acme", "en");

        assertEquals(List.of("SELECT * FROM [ccs:contentRule] WHERE ISDESCENDANTNODE('/sites/systemsite')",
                "SELECT * FROM [ccs:contentRule] WHERE ISDESCENDANTNODE('/sites/acme')"), statements);
        assertEquals(List.of("group.jahia", "acme.seamless", "acme.robust"), frame.rules().stream().map(WritingRule::id).toList());
        // The rules of systemsite are shared by every site: their scope is the group
        assertEquals(List.of("group", "site", "site"), frame.rules().stream().map(WritingRule::scope).toList());
        WritingRule seamless = frame.rules().get(1);
        assertEquals(WritingRule.Kind.REPLACE, seamless.kind());
        assertEquals(WritingRule.Severity.BLOCKING, seamless.severity());
        assertEquals("smooth", seamless.replacement());
        assertEquals(WritingRule.MatchMode.TERM, seamless.matchMode());
        assertEquals(RULES, seamless.folder());
        assertEquals(WritingRule.Severity.WARNING, frame.rules().get(2).severity());
        assertEquals(WritingRule.Kind.FORBIDDEN, frame.rules().get(2).kind());
        assertEquals("acme", frame.siteKey());
        assertEquals("en", frame.language());
    }

    @Test
    void theFrameOfSystemsiteIsItsOwnSite() throws RepositoryException {
        rule("systemsite", "jahia", "ruleId", "group.jahia", "pattern", "JAHIA");

        Frame frame = FrameReader.read(session, "systemsite", null);

        assertEquals(1, statements.size());
        assertEquals("site", frame.rules().get(0).scope());
    }

    @Test
    void aSiteThatDoesNotExist_isNotQueried() throws RepositoryException {
        rules.remove("systemsite");
        rule("acme", "robust", "ruleId", "acme.robust", "pattern", "robust");

        Frame frame = FrameReader.read(session, "acme", "en");

        assertEquals(1, statements.size());
        assertEquals(1, frame.rules().size());
    }

    @Test
    void leavesOutEveryRuleThatIsNoWritingRuleOfTheDay() throws RepositoryException {
        rule("acme", "off", "ruleId", "acme.off", "pattern", "off", "enabled", false);
        rule("acme", "on", "ruleId", "acme.on", "pattern", "on", "enabled", true);
        rule("acme", "threshold", "ruleId", "seo.title", "pattern", "x", "evaluator", "threshold");
        rule("acme", "blank", "ruleId", "acme.blank", "pattern", "  ");
        rule("acme", "none", "ruleId", "acme.none");
        rule("acme", "glossary", "ruleId", "acme.glossary", "pattern", "token", "kind", "glossary");
        rule("acme", "weird", "ruleId", "acme.weird", "pattern", "x", "kind", "nonsense");
        rule("acme", "expired", "ruleId", "acme.expired", "pattern", "x", "validUntil", day(TODAY.minusDays(1)));
        rule("acme", "later", "ruleId", "acme.later", "pattern", "x", "validFrom", day(TODAY.plusDays(1)));
        rule("acme", "today", "ruleId", "acme.today", "pattern", "x", "validFrom", day(TODAY), "validUntil", day(TODAY));
        // A node created in live never went through a workflow: it never reaches a model
        rule("acme", "visitor", "ruleId", "acme.visitor", "pattern", "x", "j:originWS", "live");
        rule("acme", "edited", "ruleId", "acme.edited", "pattern", "x", "j:originWS", "default");

        Frame frame = FrameReader.read(session, "acme", "en");

        assertEquals(List.of("acme.edited", "acme.on", "acme.today"), frame.rules().stream().map(WritingRule::id).toList());
    }

    @Test
    void readsTheAdviceInTheLanguageAsked_thenTheDefaultLanguageOfTheSite_thenAnyLanguage() throws RepositoryException {
        rule("acme", "a", "ruleId", "acme.a", "pattern", "a").advice(Map.of("fr", "Conseil", "en", "Advice"));
        rule("acme", "b", "ruleId", "acme.b", "pattern", "b").advice(Map.of("en", "Advice"));
        rule("acme", "c", "ruleId", "acme.c", "pattern", "c").advice(Map.of("de", "Rat"));
        rule("acme", "d", "ruleId", "acme.d", "pattern", "d").advice(Map.of()).realAdvice("Plain advice");
        rule("acme", "e", "ruleId", "acme.e", "pattern", "e").advice(Map.of());

        Frame frame = FrameReader.read(session, "acme", "fr");

        assertEquals(java.util.Arrays.asList("Conseil", "Advice", "Rat", "Plain advice", null),
                frame.rules().stream().map(WritingRule::justification).toList());
    }

    @Test
    void readsTheExamplesAndTheFormsTrimmed_withNoBlankOne() throws RepositoryException {
        rule("acme", "a", "ruleId", "acme.a", "pattern", "developer", "wrongExamples", List.of(" A dev ", "", " "),
                "rightExamples", "A developer", "patternForms", List.of(" developers ", " "), "replacementForms", List.of(),
                "owner", "legal", "decidedOn", day(LocalDate.of(2026, 3, 1)), "ruleLanguage", "en", "patternLanguage", "en");

        WritingRule rule = FrameReader.read(session, "acme", "en").rules().get(0);

        assertEquals(List.of("A dev"), rule.wrongExamples());
        assertEquals(List.of("A developer"), rule.rightExamples());
        assertEquals(List.of("developers"), rule.patternForms());
        assertEquals(List.of(), rule.replacementForms());
        assertEquals("legal", rule.owner());
        assertEquals(LocalDate.of(2026, 3, 1), rule.decidedOn());
        assertEquals("en", rule.language());
        assertEquals("en", rule.patternLanguage());
    }

    @Test
    void readsTheDayThatWasPicked_inTheZoneOfTheStoredValue() throws RepositoryException {
        // jContent stores midnight UTC; an older value is midnight in the zone of the server
        Calendar utc = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(2026, Calendar.MARCH, 1);
        Calendar tokyo = new GregorianCalendar(TimeZone.getTimeZone("Asia/Tokyo"));
        tokyo.clear();
        tokyo.set(2026, Calendar.MARCH, 1);
        RuleNode rule = new RuleNode(RULES + "/a");
        rule.properties.put("utc", utc);
        rule.properties.put("tokyo", tokyo);

        assertEquals(LocalDate.of(2026, 3, 1), FrameReader.day(rule.node, "utc"));
        assertEquals(LocalDate.of(2026, 3, 1), FrameReader.day(rule.node, "tokyo"));
        assertNull(FrameReader.day(rule.node, "missing"));
    }

    @Test
    void aRuleThatTranslatesATerm_isAlsoATermOfTheGlossaryOfItsLanguage() throws RepositoryException {
        rule("acme", "token-fr", "ruleId", "glossary.token-fr", "pattern", " access token ", "kind", "replace",
                "matchMode", "term", "replacement", " jeton d'accès ", "ruleLanguage", "fr", "patternLanguage", "en",
                "patternForms", List.of("access tokens"), "replacementForms", List.of("jetons d'accès"));
        rule("acme", "token-de", "ruleId", "glossary.token-de", "pattern", "access token", "kind", "replace",
                "matchMode", "term", "replacement", "Zugriffstoken", "ruleLanguage", "de", "patternLanguage", "en");
        // Not a term: a regular expression, a rule with no language of its pattern, a forbidden term
        rule("acme", "regex", "ruleId", "acme.regex", "pattern", "tok.n", "kind", "replace", "matchMode", "regex",
                "replacement", "jeton", "ruleLanguage", "fr", "patternLanguage", "en");
        rule("acme", "nolang", "ruleId", "acme.nolang", "pattern", "token", "kind", "replace", "replacement", "jeton",
                "ruleLanguage", "fr");
        rule("acme", "forbidden", "ruleId", "acme.forbidden", "pattern", "token", "ruleLanguage", "fr", "patternLanguage", "en");

        Frame french = FrameReader.read(session, "acme", "fr");
        Frame all = FrameReader.read(session, "acme", null);

        assertEquals(List.of(new GlossaryTerm("glossary.token-fr", "access token", "en", List.of("access tokens"),
                "jeton d'accès", "fr", List.of("jetons d'accès"), null, null, GlossaryTerm.Status.APPROVED, "site")),
                french.glossary());
        assertEquals(5, french.rules().size(), "every rule stays a rule of the frame");
        assertEquals(List.of("glossary.token-de", "glossary.token-fr"), all.glossary().stream().map(GlossaryTerm::id).toList());
    }

    @Test
    void aTermNeedsALanguageCodeOnBothSides() {
        WritingRule rule = new WritingRule("g", WritingRule.Kind.REPLACE, "token", WritingRule.MatchMode.TERM, "jeton",
                "fr", WritingRule.Severity.WARNING, null, "site", null, null, null, null, null, null, null, null, "en", null);

        assertEquals("g", FrameReader.term(rule).id());
        assertNull(FrameReader.term(withLanguages(rule, "fr", "English")));
        assertNull(FrameReader.term(withLanguages(rule, "fr/x", "en")));
        assertNull(FrameReader.term(withLanguages(rule, " ", "en")));
    }

    @Test
    void theFingerprintFollowsTheContentOfTheRules_notTheirNodes() throws RepositoryException {
        assertNull(FrameReader.read(session, "acme", "en").fingerprint(), "no rule, no fingerprint");

        rule("acme", "robust", "ruleId", "acme.robust", "pattern", "robust");
        String first = FrameReader.read(session, "acme", "en").fingerprint();
        assertEquals(first, FrameReader.read(session, "acme", "en").fingerprint());

        // A new import of the same rule, under another node, keeps the fingerprint
        rules.get("acme").clear();
        rule("acme", "robust-2", "ruleId", "acme.robust", "pattern", "robust");
        assertEquals(first, FrameReader.read(session, "acme", "en").fingerprint());

        rules.get("acme").clear();
        rule("acme", "robust", "ruleId", "acme.robust", "pattern", "robust", "blocking", true);
        assertNotEquals(first, FrameReader.read(session, "acme", "en").fingerprint());
    }

    @Test
    void stringsReadsASingleOrAMultipleProperty() throws RepositoryException {
        RuleNode rule = new RuleNode(RULES + "/a");
        rule.properties.put("one", "x");
        rule.properties.put("many", List.of("x", "y"));

        assertEquals(List.of("x"), FrameReader.strings(rule.node, "one"));
        assertEquals(List.of("x", "y"), FrameReader.strings(rule.node, "many"));
        assertEquals(List.of(), FrameReader.strings(rule.node, "none"));
    }

    private static WritingRule withLanguages(WritingRule rule, String language, String patternLanguage) {
        return new WritingRule(rule.id(), rule.kind(), rule.pattern(), rule.matchMode(), rule.replacement(), language,
                rule.severity(), null, rule.scope(), null, null, null, null, null, null, null, null, patternLanguage, null);
    }

    private static Calendar day(LocalDate day) {
        Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(day.getYear(), day.getMonthValue() - 1, day.getDayOfMonth());
        return calendar;
    }

    /** A rule node in memory: its properties, and the translation nodes of its real node that hold its advice. */
    private static final class RuleNode implements Answer<Object> {

        final Map<String, Object> properties = new LinkedHashMap<>();
        final JCRNodeWrapper node;
        private final String path;
        private final JCRNodeWrapper parent;
        private Map<String, String> advice = Map.of();
        private String realAdvice;

        RuleNode(String path) {
            this.path = path;
            String parentPath = path.substring(0, path.lastIndexOf('/'));
            parent = mock(JCRNodeWrapper.class, invocation -> "getPath".equals(invocation.getMethod().getName())
                    ? parentPath : RETURNS_DEFAULTS.answer(invocation));
            node = mock(JCRNodeWrapper.class, this);
        }

        RuleNode advice(Map<String, String> byLanguage) {
            advice = byLanguage;
            return this;
        }

        RuleNode realAdvice(String value) {
            realAdvice = value;
            return this;
        }

        private Node real() {
            Map<String, Node> translations = new LinkedHashMap<>();
            advice.forEach((language, value) -> translations.put("j:translation_" + language,
                    holder(Map.of("advice", value))));
            return mock(Node.class, invocation -> switch (invocation.getMethod().getName()) {
                case "hasNode" -> translations.containsKey((String) invocation.getArgument(0));
                case "getNode" -> translations.get((String) invocation.getArgument(0));
                case "getNodes" -> nodes(new ArrayList<>(translations.values()));
                case "hasProperty" -> "advice".equals(invocation.getArgument(0)) && realAdvice != null;
                case "getProperty" -> property(realAdvice);
                default -> RETURNS_DEFAULTS.answer(invocation);
            });
        }

        private static Node holder(Map<String, String> values) {
            return mock(Node.class, invocation -> switch (invocation.getMethod().getName()) {
                case "hasProperty" -> values.containsKey((String) invocation.getArgument(0));
                case "getProperty" -> property(values.get((String) invocation.getArgument(0)));
                default -> RETURNS_DEFAULTS.answer(invocation);
            });
        }

        @Override
        public Object answer(InvocationOnMock invocation) throws Throwable {
            Object[] args = invocation.getArguments();
            return switch (invocation.getMethod().getName()) {
                case "getPath", "toString" -> path;
                case "getParent" -> parent;
                case "hasProperty" -> properties.containsKey((String) args[0]);
                case "getProperty" -> property(properties.get((String) args[0]));
                case "getPropertyAsString" -> properties.get((String) args[0]) instanceof String value ? value : null;
                case "getRealNode" -> real();
                default -> RETURNS_DEFAULTS.answer(invocation);
            };
        }

        private static JCRPropertyWrapper property(Object value) {
            return mock(JCRPropertyWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
                case "getString" -> String.valueOf(value);
                case "getBoolean" -> value;
                case "getDate" -> value;
                case "isMultiple" -> value instanceof List;
                case "getValues" -> ((List<?>) value).stream().map(item -> {
                    JCRValueWrapper wrapped = mock(JCRValueWrapper.class, call -> "getString".equals(call.getMethod().getName())
                            ? String.valueOf(item) : RETURNS_DEFAULTS.answer(call));
                    return wrapped;
                }).toArray(JCRValueWrapper[]::new);
                default -> RETURNS_DEFAULTS.answer(invocation);
            });
        }
    }

    private static NodeIterator nodes(List<Node> nodes) {
        Iterator<Node> items = nodes.iterator();
        return mock(NodeIterator.class, invocation -> switch (invocation.getMethod().getName()) {
            case "hasNext" -> items.hasNext();
            case "next", "nextNode" -> items.next();
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
    }

    private static JCRNodeIteratorWrapper iterator(List<JCRNodeWrapper> nodes) {
        Iterator<JCRNodeWrapper> items = new ArrayList<>(nodes).iterator();
        return mock(JCRNodeIteratorWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
            case "iterator" -> items;
            case "hasNext" -> items.hasNext();
            case "next", "nextNode" -> items.next();
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
    }
}
