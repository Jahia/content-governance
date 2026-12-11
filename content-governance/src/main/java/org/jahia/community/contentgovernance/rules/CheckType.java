package org.jahia.community.contentgovernance.rules;

import java.util.Arrays;
import java.util.List;

/**
 * The kind of check of a rule, which its property {@value RuleValues#CHECK_TYPE} names, and which decides what checks
 * the rule. The fields of each kind are on a mixin of {@code jmix:dynamicFieldset}, so jContent shows only the fields
 * of the kind that the editor picks. Example: a rule of the kind {@link #CODE}, such as {@code seo.title}, shows its
 * check, its unit and its limits, and no pattern.
 */
public enum CheckType {

    /** A writing rule: the pattern engine of Content Governance reports each match of its pattern, with no model. */
    PATTERN("ccsmix:patternCheck", List.of(RuleValues.KIND, RuleValues.PATTERN, RuleValues.MATCH_MODE,
            RuleValues.REPLACEMENT, RuleValues.RULE_LANGUAGE, RuleValues.PATTERN_FORMS, RuleValues.REPLACEMENT_FORMS,
            RuleValues.PATTERN_LANGUAGE, RuleValues.WRONG_EXAMPLES, RuleValues.RIGHT_EXAMPLES, RuleValues.OWNER,
            RuleValues.DECIDED_ON, RuleValues.VALID_FROM, RuleValues.VALID_UNTIL)),
    /**
     * A prompt: the AI engine that a module registers checks the text against the advice of the rule, and a score of
     * minimum or more passes. The drawer shows its result as its view states, with the labels of its values.
     */
    AI("ccsmix:aiCheck", List.of(RuleValues.MINIMUM, RuleValues.VIEW, RuleValues.VALUE_LABELS)),
    /**
     * The check that a module registers under the id of {@value RuleValues#EVALUATOR} measures or finds something,
     * such as the length of a title, and compares a measure with the limits. Only this kind names a check.
     */
    CODE("ccsmix:codeCheck", List.of(RuleValues.EVALUATOR, RuleValues.UNIT, RuleValues.MINIMUM, RuleValues.MAXIMUM,
            RuleValues.VIEW, RuleValues.VALUE_LABELS));

    /** The evaluator of a pattern rule before version 2.0.0, when every rule named a check. */
    static final String LEGACY_PATTERN = "pattern";
    /** The evaluators of an AI rule before version 2.0.0: the checks of ai-assistant. */
    static final List<String> LEGACY_AI = List.of("model", "aiReview");

    private final String mixin;
    private final List<String> keys;

    CheckType(String mixin, List<String> keys) {
        this.mixin = mixin;
        this.keys = keys;
    }

    /** The mixin that holds the fields of the kind. */
    public String mixin() {
        return mixin;
    }

    /** The keys of {@link RuleValues} that only this kind holds, on its mixin or on the mixin of a {@link RuleGroup}. */
    public List<String> keys() {
        return keys;
    }

    /**
     * @param value the value of {@value RuleValues#CHECK_TYPE}, such as {@code CODE}
     * @return its kind, or null for no value or an unknown one
     */
    public static CheckType of(Object value) {
        return value == null ? null
                : Arrays.stream(values()).filter(type -> type.name().equals(value.toString())).findFirst().orElse(null);
    }

    /**
     * The kind of a rule that names none, from the evaluator that a version before 1.12.0 wrote: {@link #PATTERN} for
     * {@value #LEGACY_PATTERN} or no evaluator, {@link #AI} for {@code model} and {@code aiReview}, and {@link #CODE}
     * for any other check.
     */
    static CheckType ofEvaluator(String evaluator) {
        if (evaluator == null || evaluator.isBlank() || LEGACY_PATTERN.equals(evaluator)) {
            return PATTERN;
        }
        return LEGACY_AI.contains(evaluator) ? AI : CODE;
    }

    /**
     * True when a rule of a kind can hold a key. A key of no kind, such as {@code severity}, is on every rule.
     *
     * @param type the kind of the rule, or null for a rule that names none
     */
    static boolean holds(CheckType type, String key) {
        boolean typed = Arrays.stream(values()).anyMatch(any -> any.keys.contains(key));
        return !typed || type != null && type.keys.contains(key);
    }
}
