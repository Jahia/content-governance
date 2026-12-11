package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRPropertyWrapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RuleNodesTest {

    private static final Map<String, Object> TITLE = Map.of(RuleValues.RULE_ID, "seo.title",
            RuleValues.EVALUATOR, "threshold", RuleValues.CHECK_TYPE, "CODE", RuleValues.SEVERITY, "serious",
            RuleValues.UNIT, "characters", RuleValues.MINIMUM, 30.0, RuleValues.MAXIMUM, 60.0);

    @Test
    @DisplayName("a write puts the mixin of the check type on the node before its keys, and takes the mixin of another type off first")
    void write_putsTheMixinOfTheCheckTypeFirst() throws RepositoryException {
        JCRNodeWrapper node = ruleNode(Map.of());
        when(node.isNodeType(CheckType.AI.mixin())).thenReturn(true);

        RuleNodes.write(node, TITLE, true);

        InOrder order = inOrder(node);
        order.verify(node).removeMixin(CheckType.AI.mixin());
        order.verify(node).addMixin(CheckType.CODE.mixin());
        order.verify(node).setProperty(RuleValues.UNIT, "characters");
        verify(node).setProperty(RuleValues.CHECK_TYPE, "CODE");
        verify(node, never()).removeMixin(CheckType.PATTERN.mixin());
    }

    @Test
    @DisplayName("a write puts the mixin of the limits on a code rule that has a limit, and an exact write takes it off a code rule that has none")
    void write_putsTheMixinOfEachGroupThatTheValuesUse() throws RepositoryException {
        JCRNodeWrapper title = ruleNode(Map.of());

        RuleNodes.write(title, TITLE, true);

        InOrder order = inOrder(title);
        order.verify(title).addMixin(RuleGroup.LIMITS.mixin());
        order.verify(title).setProperty(RuleValues.MINIMUM, 30.0);

        JCRNodeWrapper imageAlt = ruleNode(Map.of());
        when(imageAlt.isNodeType(CheckType.CODE.mixin())).thenReturn(true);
        when(imageAlt.isNodeType(RuleGroup.LIMITS.mixin())).thenReturn(true);

        RuleNodes.write(imageAlt, Map.of(RuleValues.RULE_ID, "axe.image-alt", RuleValues.CHECK_TYPE, "CODE",
                RuleValues.EVALUATOR, "axe"), true);

        verify(imageAlt).removeMixin(RuleGroup.LIMITS.mixin());
        verify(imageAlt, never()).addMixin(anyString());
    }

    @Test
    @DisplayName("a node that becomes an AI rule loses the mixins of the code rule, its limits included, before it takes its own")
    void mixIn_takesTheGroupsOfAnotherTypeOff() throws RepositoryException {
        JCRNodeWrapper node = ruleNode(Map.of());
        when(node.isNodeType(CheckType.CODE.mixin())).thenReturn(true);
        when(node.isNodeType(RuleGroup.LIMITS.mixin())).thenReturn(true);

        assertThat(RuleNodes.mixIn(node, CheckType.AI)).isTrue();

        InOrder order = inOrder(node);
        order.verify(node).removeMixin(RuleGroup.LIMITS.mixin());
        order.verify(node).removeMixin(CheckType.CODE.mixin());
        order.verify(node).addMixin(CheckType.AI.mixin());
    }

    @Test
    @DisplayName("a fill puts the mixin of the score labels on an AI rule before it writes its labels")
    void fillMissing_putsTheMixinOfTheGroupOfAKey() throws RepositoryException {
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "ai.voice", RuleValues.CHECK_TYPE, "AI"));

        RuleNodes.fillMissing(node, Map.of(RuleValues.RULE_ID, "ai.voice", RuleValues.CHECK_TYPE, "AI",
                RuleValues.VALUE_LABELS, "voice: Voice score"));

        InOrder order = inOrder(node);
        order.verify(node).addMixin(RuleGroup.SCORE_LABELS.mixin());
        order.verify(node).setProperty(RuleValues.VALUE_LABELS, "voice: Voice score");
    }

    @Test
    @DisplayName("a converted term takes the mixin of each group of a pattern rule whose field it holds, and of no other group")
    void addGroups_addsTheMixinOfEachGroupInUse() throws RepositoryException {
        Node node = mock(Node.class);

        RuleNodes.addGroups(node, CheckType.PATTERN, List.of(RuleValues.PATTERN, RuleValues.REPLACEMENT,
                RuleValues.PATTERN_FORMS));

        verify(node).addMixin(RuleGroup.REPLACEMENT.mixin());
        verify(node).addMixin(RuleGroup.FORMS.mixin());
        verify(node, never()).addMixin(RuleGroup.EXAMPLES.mixin());
        verify(node, never()).addMixin(RuleGroup.DECISION.mixin());
    }

    @Test
    @DisplayName("a node that holds the mixin of its check type keeps it")
    void mixIn_keepsTheMixinThatTheNodeHolds() throws RepositoryException {
        JCRNodeWrapper node = ruleNode(Map.of());
        when(node.isNodeType(CheckType.CODE.mixin())).thenReturn(true);

        assertThat(RuleNodes.mixIn(node, CheckType.CODE)).isFalse();

        verify(node, never()).addMixin(anyString());
        verify(node, never()).removeMixin(anyString());
    }

    @Test
    @DisplayName("a node of the check type AI gets the minimum of a shipped rule of the type CODE, and no unit and no maximum")
    void fillMissing_leavesOutTheKeysOfAnotherCheckType() throws RepositoryException {
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "seo.title", RuleValues.EVALUATOR, "model",
                RuleValues.CHECK_TYPE, "AI", RuleValues.SEVERITY, "serious"));

        assertThat(RuleNodes.fillMissing(node, TITLE)).isTrue();

        verify(node).setProperty(RuleValues.MINIMUM, 30.0);
        verify(node, never()).setProperty(eq(RuleValues.UNIT), anyString());
        verify(node, never()).setProperty(eq(RuleValues.MAXIMUM), anyDouble());
        verify(node, never()).addMixin(anyString());
    }

    @Test
    @DisplayName("a node with no check type takes the one of the shipped rule, with its mixin, and then its keys")
    void fillMissing_givesTheCheckTypeOfTheValues() throws RepositoryException {
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "seo.title", RuleValues.EVALUATOR, "threshold"));

        RuleNodes.fillMissing(node, TITLE);

        InOrder order = inOrder(node);
        order.verify(node).addMixin(CheckType.CODE.mixin());
        order.verify(node).setProperty(RuleValues.CHECK_TYPE, "CODE");
        order.verify(node).setProperty(RuleValues.UNIT, "characters");
    }

    @Test
    @DisplayName("a rule node of the tree takes the subdomain of its parent node, and a write leaves the property out and marks the node")
    void treeNode_takesTheSubdomainOfItsParent() throws RepositoryException {
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "seo.title", RuleValues.SUBDOMAIN, "stale"));
        JCRNodeWrapper seo = mock(JCRNodeWrapper.class);
        when(seo.isNodeType(ContentDomains.SUBDOMAIN_TYPE)).thenReturn(true);
        JCRPropertyWrapper id = mock(JCRPropertyWrapper.class);
        when(id.getString()).thenReturn("seo");
        when(seo.hasProperty(DomainValues.Level.SUBDOMAIN.idProperty())).thenReturn(true);
        when(seo.getProperty(DomainValues.Level.SUBDOMAIN.idProperty())).thenReturn(id);
        when(node.getParent()).thenReturn(seo);

        assertThat(RuleNodes.parentSubdomain(node)).isEqualTo("seo");
        assertThat(RuleNodes.read(node)).containsEntry(RuleValues.SUBDOMAIN, "seo");

        Map<String, Object> moved = new HashMap<>(TITLE);
        moved.put(RuleValues.SUBDOMAIN, "accessibility");
        RuleNodes.write(node, moved, true);
        verify(node, never()).setProperty(eq(RuleValues.SUBDOMAIN), anyString());
        verify(node).addMixin(RuleNodes.TREE_RULE);
    }

    @Test
    @DisplayName("a rule node that an administrator moved out of the tree loses the mark of the tree")
    void markPlace_takesTheMarkOffANodeOutsideTheTree() throws RepositoryException {
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "brand.tone"));
        when(node.isNodeType(RuleNodes.TREE_RULE)).thenReturn(true);

        assertThat(RuleNodes.markPlace(node)).isTrue();

        verify(node).removeMixin(RuleNodes.TREE_RULE);
    }

    @Test
    @DisplayName("a rule node outside the tree names its subdomain, and a write sets it, but a fill never does")
    void nodeOutsideTheTree_namesItsSubdomain() throws RepositoryException {
        JCRNodeWrapper node = ruleNode(Map.of(RuleValues.RULE_ID, "brand.tone", RuleValues.SUBDOMAIN, "writing"));

        assertThat(RuleNodes.parentSubdomain(node)).isNull();
        assertThat(RuleNodes.read(node)).containsEntry(RuleValues.SUBDOMAIN, "writing");

        Map<String, Object> values = new HashMap<>(TITLE);
        values.put(RuleValues.SUBDOMAIN, "seo");
        RuleNodes.write(node, values, true);
        verify(node).setProperty(RuleValues.SUBDOMAIN, "seo");

        JCRNodeWrapper bare = ruleNode(Map.of(RuleValues.RULE_ID, "seo.title", RuleValues.EVALUATOR, "threshold",
                RuleValues.CHECK_TYPE, "CODE"));
        RuleNodes.fillMissing(bare, values);
        verify(bare, never()).setProperty(eq(RuleValues.SUBDOMAIN), anyString());
    }

    /** A rule node outside the tree with these values, a text, a number or a flag each, and no translation. */
    static JCRNodeWrapper ruleNode(Map<String, Object> values) throws RepositoryException {
        JCRNodeWrapper node = mock(JCRNodeWrapper.class);
        when(node.getParent()).thenReturn(mock(JCRNodeWrapper.class));
        for (Map.Entry<String, Object> entry : new HashMap<>(values).entrySet()) {
            JCRPropertyWrapper property = mock(JCRPropertyWrapper.class);
            Object value = entry.getValue();
            when(property.getString()).thenReturn(value.toString());
            if (value instanceof Double number) {
                when(property.getDouble()).thenReturn(number);
            }
            if (value instanceof Boolean flag) {
                when(property.getBoolean()).thenReturn(flag);
            }
            when(node.hasProperty(entry.getKey())).thenReturn(true);
            when(node.getProperty(entry.getKey())).thenReturn(property);
        }
        Node real = mock(Node.class);
        NodeIterator noTranslation = mock(NodeIterator.class);
        when(real.getNodes("j:translation_*")).thenReturn(noTranslation);
        when(node.getRealNode()).thenReturn(real);
        return node;
    }
}
