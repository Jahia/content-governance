package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.JCRNodeWrapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LegacyRuleGroupsTest {

    @Test
    @DisplayName("a code rule whose repository node holds a limit takes the mixin of the limits, and one with no limit takes nothing")
    void convert_givesTheLimitsToACodeRuleThatHasOne() throws RepositoryException {
        JCRNodeWrapper title = RuleNodesTest.ruleNode(Map.of(RuleValues.RULE_ID, "seo.title",
                RuleValues.CHECK_TYPE, "CODE"));
        when(title.getRealNode().hasProperty(RuleValues.MAXIMUM)).thenReturn(true);
        JCRNodeWrapper imageAlt = RuleNodesTest.ruleNode(Map.of(RuleValues.RULE_ID, "axe.image-alt",
                RuleValues.CHECK_TYPE, "CODE"));

        assertThat(LegacyRuleGroups.convert(title)).isTrue();
        assertThat(LegacyRuleGroups.convert(imageAlt)).isFalse();

        verify(title).addMixin(RuleGroup.LIMITS.mixin());
        verify(imageAlt, never()).addMixin(anyString());
    }

    @Test
    @DisplayName("an AI rule whose translation holds value labels takes the mixin of the score labels")
    void convert_givesTheScoreLabelsToAnAiRuleWithTranslatedLabels() throws RepositoryException {
        JCRNodeWrapper voice = RuleNodesTest.ruleNode(Map.of(RuleValues.RULE_ID, "ai.voice", RuleValues.CHECK_TYPE, "AI"));
        Node english = mock(Node.class);
        when(english.hasProperty(RuleValues.VALUE_LABELS)).thenReturn(true);
        NodeIterator translations = mock(NodeIterator.class);
        when(translations.hasNext()).thenReturn(true, false);
        when(translations.nextNode()).thenReturn(english);
        when(voice.getRealNode().getNodes("j:translation_*")).thenReturn(translations);

        assertThat(LegacyRuleGroups.convert(voice)).isTrue();

        verify(voice).addMixin(RuleGroup.SCORE_LABELS.mixin());
    }

    @Test
    @DisplayName("a node that holds the mixin of its group, or names no check type, takes no group")
    void convert_leavesANodeThatNeedsNoGroup() throws RepositoryException {
        JCRNodeWrapper title = RuleNodesTest.ruleNode(Map.of(RuleValues.RULE_ID, "seo.title",
                RuleValues.CHECK_TYPE, "CODE"));
        when(title.getRealNode().hasProperty(RuleValues.UNIT)).thenReturn(true);
        when(title.isNodeType(RuleGroup.LIMITS.mixin())).thenReturn(true);
        JCRNodeWrapper bare = RuleNodesTest.ruleNode(Map.of(RuleValues.RULE_ID, "seo.title"));
        when(bare.getRealNode().hasProperty(RuleValues.UNIT)).thenReturn(true);

        assertThat(LegacyRuleGroups.convert(title)).isFalse();
        assertThat(LegacyRuleGroups.convert(bare)).isFalse();

        verify(title, never()).addMixin(eq(RuleGroup.LIMITS.mixin()));
        verify(bare, never()).addMixin(anyString());
    }
}
