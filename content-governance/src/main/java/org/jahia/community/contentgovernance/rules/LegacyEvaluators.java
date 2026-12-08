package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.Property;
import javax.jcr.RepositoryException;
import javax.jcr.nodetype.ConstraintViolationException;
import javax.jcr.query.Query;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Removes the evaluator of each rule node of the check type PATTERN or AI, when the module starts on the processing
 * server, as {@link RuleSeeder#activate} states. A version before 2.0.0 wrote an evaluator on every rule, such as
 * {@code pattern} or {@code aiReview}. Only a code rule names a check now, and only the mixin of the check type CODE
 * declares {@value RuleValues#EVALUATOR}, so only the node of the repository shows the value on another rule.
 *
 * <p>A node that nobody changed keeps a fingerprint of nobody changed it, so that the seeder gives it the new shipped
 * values. Example: the node of {@code ai.voice} loses the evaluator {@code aiReview}, and the node of
 * {@code seo.title} keeps the evaluator {@code threshold}.</p>
 *
 * <p>Jackrabbit refuses to remove a property that no type of its node declares, with "no matching property definition
 * found". So the node takes the mixin {@value #DECLARING_MIXIN} for the removal, and loses it in the same save.</p>
 */
final class LegacyEvaluators {

    /** The mixin that declares the evaluator of a pattern or AI rule while the evaluator is removed. */
    static final String DECLARING_MIXIN = "ccsmix:legacyEvaluator";

    private static final Logger logger = LoggerFactory.getLogger(LegacyEvaluators.class);

    private LegacyEvaluators() {
    }

    /** Converts the rule nodes of the edit and the live workspace. A failure is logged, and the module starts anyway. */
    static void migrate() {
        for (String workspace : List.of("default", "live")) {
            try {
                int converted = JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, workspace,
                        Locale.ENGLISH, (JCRCallback<Integer>) LegacyEvaluators::migrate);
                if (converted > 0) {
                    logger.info("Removed the evaluator of {} pattern and AI rules in the workspace {}", converted,
                            workspace);
                }
            } catch (RepositoryException | RuntimeException e) {
                logger.warn("The pattern and AI rules of the workspace {} could not all lose their evaluator", workspace, e);
            }
        }
    }

    private static int migrate(JCRSessionWrapper session) throws RepositoryException {
        // The query names the check type only: the node of Jahia no longer declares the evaluator of these rules.
        Query query = session.getWorkspace().getQueryManager().createQuery("SELECT * FROM [" + ContentRules.TYPE
                + "] WHERE [" + RuleValues.CHECK_TYPE + "] = '" + CheckType.PATTERN.name() + "' OR ["
                + RuleValues.CHECK_TYPE + "] = '" + CheckType.AI.name() + "'", Query.JCR_SQL2);
        List<JCRNodeWrapper> found = new ArrayList<>();
        NodeIterator nodes = query.execute().getNodes();
        while (nodes.hasNext()) {
            found.add((JCRNodeWrapper) nodes.nextNode());
        }
        int converted = 0;
        for (JCRNodeWrapper node : found) {
            if (convert(node)) {
                converted++;
            }
        }
        if (session.hasPendingChanges()) {
            session.save();
        }
        return converted;
    }

    /** @return true when the node held an evaluator, which it no longer holds */
    static boolean convert(JCRNodeWrapper node) throws RepositoryException {
        Node real = node.getRealNode();
        if (real == null || !real.hasProperty(RuleValues.EVALUATOR)
                || CheckType.of(RuleNodes.text(node, RuleValues.CHECK_TYPE)) == CheckType.CODE) {
            return false;
        }
        Map<String, Object> values = RuleNodes.read(node);
        Map<String, Object> before = new HashMap<>(values);
        before.put(RuleValues.EVALUATOR, real.getProperty(RuleValues.EVALUATOR).getString());
        String seeded = RuleNodes.text(node, RuleNodes.SEED_DIGEST);
        boolean unchanged = seeded != null && seeded.equals(RuleValues.digest(before));
        remove(real);
        if (unchanged) {
            node.setProperty(RuleNodes.SEED_DIGEST, RuleValues.digest(values));
        }
        return true;
    }

    /**
     * Removes the evaluator of the node. When no type of the node declares it any longer, the node holds the mixin
     * {@value #DECLARING_MIXIN} for the removal only.
     */
    private static void remove(Node real) throws RepositoryException {
        Property evaluator = real.getProperty(RuleValues.EVALUATOR);
        if (isDeclared(evaluator)) {
            evaluator.remove();
            return;
        }
        real.addMixin(DECLARING_MIXIN);
        real.getProperty(RuleValues.EVALUATOR).remove();
        real.removeMixin(DECLARING_MIXIN);
    }

    /** @return false when no type of the node declares the property, as Jackrabbit answers then */
    private static boolean isDeclared(Property property) throws RepositoryException {
        try {
            return property.getDefinition() != null;
        } catch (ConstraintViolationException e) {
            return false;
        }
    }
}
