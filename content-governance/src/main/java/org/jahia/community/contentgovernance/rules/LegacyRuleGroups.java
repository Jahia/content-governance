package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import javax.jcr.query.Query;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Gives each rule node the mixins of the {@link RuleGroup}s whose values it holds, and the mark
 * {@value RuleNodes#TREE_RULE} of its place, when the module starts on the processing server, as
 * {@link RuleSeeder#activate} states. Version 2.0.0 moved the unit and the limits of a code rule to
 * {@code ccsmix:codeLimits}, and the value labels of an AI rule to {@code ccsmix:scoreLabels}, so only the node of the
 * repository shows them on a node of before. The mixin declares them again, and the node reads as before, so its
 * fingerprint stays.
 *
 * <p>Example: the node of {@code seo.title} takes {@code ccsmix:codeLimits}, which shows its unit and its limits
 * again, and the node of {@code axe.image-alt}, which has no limit, takes nothing.</p>
 */
final class LegacyRuleGroups {

    private static final Logger logger = LoggerFactory.getLogger(LegacyRuleGroups.class);
    private static final String TRANSLATIONS = "j:translation_*";

    private LegacyRuleGroups() {
    }

    /** Converts the rule nodes of the edit and the live workspace. A failure is logged, and the module starts anyway. */
    static void migrate() {
        for (String workspace : List.of("default", "live")) {
            try {
                int converted = JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, workspace,
                        Locale.ENGLISH, (JCRCallback<Integer>) LegacyRuleGroups::convertAll);
                if (converted > 0) {
                    logger.info("Gave the mixins of their groups and of their place to {} content rules in the "
                            + "workspace {}", converted, workspace);
                }
            } catch (RepositoryException | RuntimeException e) {
                logger.warn("The content rules of the workspace {} could not all get the mixins of their groups",
                        workspace, e);
            }
        }
    }

    /**
     * Converts and saves each rule node on its own: a node that the repository refuses is left as it is, with a
     * warning, and the other nodes of the workspace still convert.
     */
    private static int convertAll(JCRSessionWrapper session) throws RepositoryException {
        Query query = session.getWorkspace().getQueryManager().createQuery("SELECT * FROM [" + ContentRules.TYPE + "]",
                Query.JCR_SQL2);
        List<JCRNodeWrapper> found = new ArrayList<>();
        NodeIterator nodes = query.execute().getNodes();
        while (nodes.hasNext()) {
            found.add((JCRNodeWrapper) nodes.nextNode());
        }
        return convertAll(session, found);
    }

    /** Converts the rule nodes of a session and saves each on its own, as {@link #convertAll(JCRSessionWrapper)} states. */
    static int convertAll(JCRSessionWrapper session, List<JCRNodeWrapper> found) throws RepositoryException {
        int converted = 0;
        for (JCRNodeWrapper node : found) {
            String path = node.getPath();
            try {
                if (convert(node)) {
                    session.save();
                    converted++;
                }
            } catch (RepositoryException | RuntimeException e) {
                logger.warn("The content rule {} could not get the mixins of its groups: {}", path, e.getMessage());
                logger.debug("The refusal of {}", path, e);
                session.refresh(false);
            }
        }
        return converted;
    }

    /** @return true when the mixins of the node changed */
    static boolean convert(JCRNodeWrapper node) throws RepositoryException {
        CheckType type = CheckType.of(RuleNodes.text(node, RuleValues.CHECK_TYPE));
        boolean changed = type != null && restoreGroups(node, type);
        return RuleNodes.markPlace(node) || changed;
    }

    /**
     * Adds the mixin of each group of the check type whose values the node of the repository holds, on the node or,
     * for a text in a language, on a translation node.
     *
     * @return true when the node took a mixin
     */
    static boolean restoreGroups(JCRNodeWrapper node, CheckType type) throws RepositoryException {
        Node real = node.getRealNode();
        boolean changed = false;
        for (RuleGroup group : RuleGroup.of(type)) {
            if (real != null && !node.isNodeType(group.mixin()) && holdsAny(real, group.keys())) {
                node.addMixin(group.mixin());
                changed = true;
            }
        }
        return changed;
    }

    private static boolean holdsAny(Node real, List<String> keys) throws RepositoryException {
        for (String key : keys) {
            if (real.hasProperty(key)) {
                return true;
            }
        }
        NodeIterator translations = real.getNodes(TRANSLATIONS);
        while (translations != null && translations.hasNext()) {
            Node translation = translations.nextNode();
            for (String key : keys) {
                if (translation.hasProperty(key)) {
                    return true;
                }
            }
        }
        return false;
    }
}
