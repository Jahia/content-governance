package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRStoreProvider;
import org.jahia.services.content.JCRWorkspaceWrapper;
import org.jahia.services.content.QueryManagerWrapper;
import org.jahia.services.query.QueryResultAdapter;
import org.jahia.services.query.QueryResultWrapper;
import org.jahia.services.query.QueryResultWrapperImpl;
import org.jahia.services.query.QueryWrapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.Property;
import javax.jcr.RepositoryException;
import javax.jcr.nodetype.ConstraintViolationException;
import javax.jcr.query.Query;
import javax.jcr.query.QueryResult;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LegacyEvaluatorsTest {

    private static final Map<String, Object> VOICE = Map.of(RuleValues.RULE_ID, "ai.voice",
            RuleValues.CHECK_TYPE, "AI", RuleValues.SEVERITY, "moderate", RuleValues.SUBDOMAIN, "ai.review");

    @Test
    @DisplayName("an AI node that nobody changed loses its evaluator, and keeps a fingerprint of nobody changed it")
    void convert_removesTheEvaluatorOfAnUnchangedAiRule() throws RepositoryException {
        Map<String, Object> before = new HashMap<>(VOICE);
        before.put(RuleValues.EVALUATOR, "aiReview");
        Property evaluator = mock(Property.class);
        JCRNodeWrapper node = ruleNode(VOICE, RuleValues.digest(before), "aiReview", evaluator);

        assertThat(LegacyEvaluators.convert(node)).isTrue();

        verify(evaluator).remove();
        verify(node).setProperty(RuleNodes.SEED_DIGEST, RuleValues.digest(VOICE));
    }

    @Test
    @DisplayName("a pattern node that the site changed loses its evaluator and keeps its fingerprint")
    void convert_keepsTheFingerprintOfAChangedPatternRule() throws RepositoryException {
        Property evaluator = mock(Property.class);
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "brand.synergy", RuleValues.CHECK_TYPE, "PATTERN"),
                "changed by the site", "pattern", evaluator);

        assertThat(LegacyEvaluators.convert(node)).isTrue();

        verify(evaluator).remove();
        verify(node, never()).setProperty(eq(RuleNodes.SEED_DIGEST), anyString());
    }

    @Test
    @DisplayName("a code node keeps its evaluator, and a node with none is left as it is")
    void convert_leavesCodeRulesAndNodesWithNoEvaluator() throws RepositoryException {
        Property threshold = mock(Property.class);
        JCRNodeWrapper title = ruleNode(Map.of(RuleValues.RULE_ID, "seo.title", RuleValues.CHECK_TYPE, "CODE"), null,
                "threshold", threshold);
        JCRNodeWrapper bare = ruleNode(Map.of(RuleValues.RULE_ID, "brand.synergy", RuleValues.CHECK_TYPE, "PATTERN"),
                null, null, null);

        assertThat(LegacyEvaluators.convert(title)).isFalse();
        assertThat(LegacyEvaluators.convert(bare)).isFalse();

        verify(threshold, never()).remove();
    }

    @Test
    @DisplayName("a rule whose types no longer declare its evaluator holds a mixin that declares it for the time of the removal")
    void convert_declaresTheEvaluatorForTheTimeOfItsRemoval() throws RepositoryException {
        Property evaluator = mock(Property.class);
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "brand.synergy", RuleValues.CHECK_TYPE, "PATTERN"),
                null, "pattern", evaluator);
        Node real = node.getRealNode();

        assertThat(LegacyEvaluators.convert(node)).isTrue();

        InOrder order = inOrder(real, evaluator);
        order.verify(real).addMixin(LegacyEvaluators.LEGACY_MIXIN);
        order.verify(evaluator).remove();
        order.verify(real).removeMixin(LegacyEvaluators.LEGACY_MIXIN);
    }

    @Test
    @DisplayName("a rule whose types still declare its evaluator, such as a leftover code mixin, gets no mixin")
    void convert_addsNoMixinWhenATypeDeclaresTheEvaluator() throws RepositoryException {
        Property evaluator = mock(Property.class);
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "brand.synergy", RuleValues.CHECK_TYPE, "PATTERN",
                RuleValues.EVALUATOR, "threshold"), null, "threshold", evaluator);
        Node real = node.getRealNode();

        assertThat(LegacyEvaluators.convert(node)).isTrue();

        verify(evaluator).remove();
        verify(real, never()).addMixin(anyString());
    }

    @Test
    @DisplayName("a rule whose evaluator cannot go keeps it, and the other rules of the workspace lose theirs")
    void migrateWorkspace_skipsARuleThatFails() throws RepositoryException {
        Property broken = mock(Property.class);
        doThrow(new ConstraintViolationException("no matching property definition found for {}evaluator"))
                .when(broken).remove();
        JCRNodeWrapper bad = ruleNode(Map.of(RuleValues.RULE_ID, "brand.synergy", RuleValues.CHECK_TYPE, "PATTERN"),
                null, "pattern", broken);
        Property evaluator = mock(Property.class);
        JCRNodeWrapper good = ruleNode(VOICE, null, "aiReview", evaluator);
        JCRSessionWrapper session = session(bad, good);

        assertThat(LegacyEvaluators.migrateWorkspace(session)).isEqualTo(1);

        verify(evaluator).remove();
        InOrder order = inOrder(session);
        order.verify(session).refresh(false);
        order.verify(session).save();
        verify(session).save();
    }

    /** A session whose query of the pattern and AI rules finds these nodes. */
    private static JCRSessionWrapper session(JCRNodeWrapper... rules) throws RepositoryException {
        Iterator<JCRNodeWrapper> found = List.of(rules).iterator();
        NodeIterator nodes = mock(NodeIterator.class);
        when(nodes.hasNext()).thenAnswer(invocation -> found.hasNext());
        when(nodes.nextNode()).thenAnswer(invocation -> found.next());
        QueryResult rows = mock(QueryResult.class);
        when(rows.getSelectorNames()).thenReturn(new String[0]);
        when(rows.getNodes()).thenReturn(nodes);
        // The store provider gives each node back as it is: the rule nodes are JCRNodeWrapper already
        JCRStoreProvider provider = mock(JCRStoreProvider.class, invocation ->
                "getNodeWrapper".equals(invocation.getMethod().getName())
                        ? invocation.getArgument(0) : RETURNS_DEFAULTS.answer(invocation));
        JCRSessionWrapper session = mock(JCRSessionWrapper.class);
        QueryResultWrapper result = QueryResultWrapperImpl.wrap(
                List.of(new QueryResultAdapter(rows, provider, session)), Long.MAX_VALUE);
        QueryWrapper query = mock(QueryWrapper.class);
        when(query.execute()).thenReturn(result);
        QueryManagerWrapper queryManager = mock(QueryManagerWrapper.class);
        when(queryManager.createQuery(anyString(), eq(Query.JCR_SQL2))).thenReturn(query);
        JCRWorkspaceWrapper workspace = mock(JCRWorkspaceWrapper.class);
        when(workspace.getQueryManager()).thenReturn(queryManager);
        when(session.getWorkspace()).thenReturn(workspace);
        return session;
    }

    /**
     * A rule node with these values, which the node of Jahia shows, the fingerprint that a seeder kept on it, and the
     * evaluator that only the node of the repository shows.
     */
    private static JCRNodeWrapper ruleNode(Map<String, Object> values, String seedDigest, String evaluator,
                                           Property property) throws RepositoryException {
        Map<String, Object> properties = new HashMap<>(values);
        if (seedDigest != null) {
            properties.put(RuleNodes.SEED_DIGEST, seedDigest);
        }
        JCRNodeWrapper node = RuleNodesTest.ruleNode(properties);
        if (evaluator != null) {
            when(property.getString()).thenReturn(evaluator);
            Node real = node.getRealNode();
            when(real.hasProperty(RuleValues.EVALUATOR)).thenReturn(true);
            when(real.getProperty(RuleValues.EVALUATOR)).thenReturn(property);
        }
        return node;
    }
}
