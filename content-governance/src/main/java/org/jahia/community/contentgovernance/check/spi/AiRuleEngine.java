package org.jahia.community.contentgovernance.check.spi;

import java.util.List;
import java.util.Set;

/**
 * The engine that checks every rule of the check type AI. An AI rule names no check: its {@code advice} is the
 * prompt that the model reads, and its {@code minimum} the passing score. One module registers the engine as an OSGi
 * service, and Content Governance uses the first one it finds:
 *
 * <pre>
 * &#64;Component(service = AiRuleEngine.class)
 * public class ReviewEngine implements AiRuleEngine { ... }
 * </pre>
 *
 * <p>Content Governance calls {@link #evaluate} once per input, with every AI rule that runs on it. The engine
 * decides how many model calls it makes. Example: the thirteen rules of the AI review and a rule that the site adds
 * go in one call.</p>
 *
 * <p>When no engine runs, an AI rule is inactive, and Content Governance names the module ai-assistant.</p>
 *
 * <p>Thread safety: Content Governance calls one engine from several threads at once.</p>
 *
 * @since 1.4.0 of the package
 */
public interface AiRuleEngine {

    /** The module that registers the engine, which Content Governance names when none runs. */
    String PROVIDER = "ai-assistant";

    /**
     * @return the scopes in which the engine runs, such as {@link ContentCheck.Scope#PAGE} for a model call that
     * should not run on each value that an editor writes
     */
    Set<ContentCheck.Scope> scopes();

    /**
     * Checks the AI rules on one input.
     *
     * @param input what to check
     * @param rules the AI rules that the site keeps on and that run on the input, in the order of the rules of the
     *              site
     * @return one result per rule that the engine evaluated. A rule with no result is not evaluated, such as when no
     * model is configured or the user lacks the permission: it never passes. Content Governance drops a result whose
     * rule is not in {@code rules}. An engine that throws a runtime exception evaluates none of the rules.
     */
    List<CheckResult> evaluate(CheckInput input, List<? extends Rule> rules);
}
