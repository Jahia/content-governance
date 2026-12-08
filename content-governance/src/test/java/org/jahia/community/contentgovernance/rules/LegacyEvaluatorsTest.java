package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.JCRNodeWrapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.RepositoryException;
import javax.jcr.nodetype.ConstraintViolationException;
import javax.jcr.nodetype.PropertyDefinition;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
    @DisplayName("an evaluator that no type of the node declares is removed under the declaring mixin, which goes too")
    void convert_declaresAnUndeclaredEvaluatorForTheRemoval() throws RepositoryException {
        Property evaluator = mock(Property.class);
        when(evaluator.getDefinition()).thenThrow(new ConstraintViolationException(
                "no matching property definition found for {}evaluator"));
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "brand.synergy", RuleValues.CHECK_TYPE, "PATTERN"),
                null, "pattern", evaluator);
        Node real = node.getRealNode();

        assertThat(LegacyEvaluators.convert(node)).isTrue();

        InOrder order = inOrder(real, evaluator);
        order.verify(real).addMixin(LegacyEvaluators.DECLARING_MIXIN);
        order.verify(evaluator).remove();
        order.verify(real).removeMixin(LegacyEvaluators.DECLARING_MIXIN);
    }

    @Test
    @DisplayName("an evaluator that a type of the node still declares is removed without the declaring mixin")
    void convert_removesADeclaredEvaluatorWithoutTheMixin() throws RepositoryException {
        Property evaluator = mock(Property.class);
        when(evaluator.getDefinition()).thenReturn(mock(PropertyDefinition.class));
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "brand.synergy", RuleValues.CHECK_TYPE, "AI"),
                null, "aiReview", evaluator);
        Node real = node.getRealNode();

        assertThat(LegacyEvaluators.convert(node)).isTrue();

        verify(evaluator).remove();
        verify(real, never()).addMixin(anyString());
        verify(real, never()).removeMixin(anyString());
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
