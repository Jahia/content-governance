package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRStoreProvider;
import org.jahia.services.content.JCRValueWrapper;
import org.jahia.services.content.JCRWorkspaceWrapper;
import org.jahia.services.content.QueryManagerWrapper;
import org.jahia.services.query.QueryResultAdapter;
import org.jahia.services.query.QueryResultWrapper;
import org.jahia.services.query.QueryResultWrapperImpl;
import org.jahia.services.query.QueryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.jcr.InvalidItemStateException;
import javax.jcr.RepositoryException;
import javax.jcr.Value;
import javax.jcr.nodetype.ConstraintViolationException;
import javax.jcr.query.QueryResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A rule id names one rule per site: the interceptor refuses, in the edit workspace, an id that another rule node of the
 * site holds, and in a site, the id of a rule of the system site.
 */
class UniqueRuleIdsTest {

    private static final String RULES = "/sites/acme/contents/rules";

    /** The rule nodes that each query finds, by the site path of the query. */
    private final Map<String, List<JCRNodeWrapper>> found = new HashMap<>();
    private final List<String> statements = new ArrayList<>();
    private final List<String> existing = new ArrayList<>();
    private JCRSessionWrapper session;
    private String workspaceName = "default";

    @BeforeEach
    void openTheSession() {
        QueryManagerWrapper queryManager = mock(QueryManagerWrapper.class, invocation ->
                "createQuery".equals(invocation.getMethod().getName())
                        ? query(invocation.getArgument(0)) : RETURNS_DEFAULTS.answer(invocation));
        JCRWorkspaceWrapper workspace = mock(JCRWorkspaceWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
            case "getQueryManager" -> queryManager;
            case "getName" -> workspaceName;
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
        session = mock(JCRSessionWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
            case "getWorkspace" -> workspace;
            case "itemExists" -> existing.contains((String) invocation.getArgument(0));
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
    }

    /** The query of the rules of one site with one id: the result of Jahia, around a JCR result. */
    private QueryWrapper query(String statement) {
        statements.add(statement);
        String site = statement.substring(statement.indexOf("('") + 2, statement.indexOf("')"));
        List<JCRNodeWrapper> nodes = new ArrayList<>(found.getOrDefault(site, List.of()));
        Iterator<JCRNodeWrapper> items = nodes.iterator();
        JCRNodeIteratorWrapper iterator = mock(JCRNodeIteratorWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
            case "hasNext" -> items.hasNext();
            case "next", "nextNode" -> items.next();
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
        QueryResult result = mock(QueryResult.class, invocation -> switch (invocation.getMethod().getName()) {
            case "getSelectorNames" -> new String[0];
            case "getNodes" -> iterator;
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
        JCRStoreProvider provider = mock(JCRStoreProvider.class, invocation ->
                "getNodeWrapper".equals(invocation.getMethod().getName())
                        ? invocation.getArgument(0) : RETURNS_DEFAULTS.answer(invocation));
        QueryResultWrapper wrapped = QueryResultWrapperImpl.wrap(List.of(new QueryResultAdapter(result, provider, session)),
                Long.MAX_VALUE);
        return mock(QueryWrapper.class, invocation ->
                "execute".equals(invocation.getMethod().getName()) ? wrapped : RETURNS_DEFAULTS.answer(invocation));
    }

    /** A rule node at the path, saved in the session. */
    private JCRNodeWrapper rule(String path) throws RepositoryException {
        JCRNodeWrapper node = mock(JCRNodeWrapper.class);
        when(node.getPath()).thenReturn(path);
        when(node.getIdentifier()).thenReturn("id:" + path);
        when(node.getSession()).thenReturn(session);
        existing.add(path);
        return node;
    }

    /** A rule that a query finds under the site. */
    private JCRNodeWrapper found(String site, String path) throws RepositoryException {
        JCRNodeWrapper node = rule(path);
        found.computeIfAbsent(site, key -> new ArrayList<>()).add(node);
        return node;
    }

    private static Value id(String id) throws RepositoryException {
        JCRValueWrapper value = mock(JCRValueWrapper.class);
        when(value.getString()).thenReturn(id);
        return value;
    }

    private Value set(JCRNodeWrapper node, String id) throws RepositoryException {
        return new UniqueRuleIds().beforeSetValue(node, RuleValues.RULE_ID, null, id(id));
    }

    @Test
    @DisplayName("the id of a shipped rule names its module, and an id of the site names none")
    void shippedBy_namesTheModuleOfAShippedRule() {
        assertThat(UniqueRuleIds.shippedBy("seo.title")).isEqualTo("content-governance");
        assertThat(UniqueRuleIds.shippedBy("acme.tone")).isNull();
    }

    @Test
    @DisplayName("an id that another rule of the site holds is refused, with the path of that rule")
    void anIdOfAnotherRuleOfTheSite_isRefused() throws RepositoryException {
        found("/sites/acme", RULES + "/tone");
        JCRNodeWrapper node = rule(RULES + "/tone-2");

        assertThatThrownBy(() -> set(node, "acme.tone")).isInstanceOf(ConstraintViolationException.class)
                .hasMessage("The rule acme.tone already exists at " + RULES + "/tone");
        assertThat(statements.get(0)).isEqualTo("SELECT * FROM [ccs:contentRule] WHERE ISDESCENDANTNODE('/sites/acme') "
                + "AND [ruleId] = 'acme.tone'");
    }

    @Test
    @DisplayName("a rule that keeps its own id, or takes a new one, is accepted, and the value is set as it is")
    void theRuleItself_andANewId_areAccepted() throws RepositoryException {
        JCRNodeWrapper node = found("/sites/acme", RULES + "/tone");
        Value value = id("acme.tone");

        assertThat(new UniqueRuleIds().beforeSetValue(node, RuleValues.RULE_ID, null, value)).isSameAs(value);
        found.clear();
        assertThatCode(() -> set(node, "acme.voice")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a rule that the session removed and has not saved yet no longer holds its id")
    void aRemovedRule_noLongerHoldsItsId() throws RepositoryException {
        JCRNodeWrapper removed = found("/sites/acme", RULES + "/removed");
        when(removed.getIdentifier()).thenThrow(new InvalidItemStateException("removed"));
        found("/sites/acme", RULES + "/gone");
        existing.remove(RULES + "/gone");

        assertThatCode(() -> set(rule(RULES + "/tone"), "acme.tone")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("the id is quoted in the query: an id cannot change the query")
    void theIdIsQuoted() throws RepositoryException {
        set(rule(RULES + "/tone"), "acme.o'tone");

        assertThat(statements.get(0)).endsWith("AND [ruleId] = 'acme.o''tone'");
    }

    @Test
    @DisplayName("a site cannot take the id of a rule that a module ships, nor of a rule of the system site")
    void aSiteCannotTakeTheIdOfARuleOfTheSystemSite() throws RepositoryException {
        assertThatThrownBy(() -> set(rule(RULES + "/title"), "seo.title")).isInstanceOf(ConstraintViolationException.class)
                .hasMessageContaining("which the module content-governance ships");

        found("/sites/systemsite", "/sites/systemsite/contents/rules/group-tone");
        assertThatThrownBy(() -> set(rule(RULES + "/tone"), "group.tone")).isInstanceOf(ConstraintViolationException.class)
                .hasMessageContaining("at /sites/systemsite/contents/rules/group-tone");
    }

    @Test
    @DisplayName("the system site holds the rules that modules ship")
    void theSystemSite_holdsTheShippedRules() throws RepositoryException {
        JCRNodeWrapper node = rule("/sites/systemsite/contents/rules/title");

        assertThatCode(() -> set(node, "seo.title")).doesNotThrowAnyException();
        assertThat(statements).hasSize(1);
    }

    @Test
    @DisplayName("the live workspace, a node outside a site and an empty value are not checked")
    void otherWritesAreNotChecked() throws RepositoryException {
        found("/sites/acme", RULES + "/tone");
        UniqueRuleIds ids = new UniqueRuleIds();

        assertThat(ids.beforeSetValue(rule("/modules/x/rules/tone"), RuleValues.RULE_ID, null, id("acme.tone"))).isNotNull();
        assertThat(ids.beforeSetValue(rule(RULES + "/tone-2"), RuleValues.RULE_ID, null, null)).isNull();
        workspaceName = "live";
        assertThatCode(() -> set(rule(RULES + "/tone-3"), "acme.tone")).doesNotThrowAnyException();
        assertThat(statements).isEmpty();
    }

    @Test
    @DisplayName("the interceptor changes no other value")
    void otherValues_passThrough() throws RepositoryException {
        UniqueRuleIds ids = new UniqueRuleIds();
        Value[] values = {id("a")};

        assertThat(ids.beforeSetValues(null, "x", null, values)).isSameAs(values);
        assertThat(ids.afterGetValues(null, values)).isSameAs(values);
        assertThat(ids.afterGetValue(null, values[0])).isSameAs(values[0]);
    }
}
