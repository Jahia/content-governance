package org.jahia.community.contentgovernance.rules;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * A group of the fields of one {@link CheckType}, on a mixin of its own, which a rule node holds only when it has a
 * value of the group. The form of a rule then shows the group only on the rules that use it. Example: the code rule
 * {@code seo.title} of the check threshold holds {@code ccsmix:codeLimits}, with its unit and its limits, and the code
 * rule {@code axe.image-alt} holds no limit, so its form shows none.
 */
enum RuleGroup {

    /** The unit and the limits of a code rule that measures a value. */
    LIMITS(CheckType.CODE, "ccsmix:codeLimits", List.of(RuleValues.UNIT, RuleValues.MINIMUM, RuleValues.MAXIMUM)),
    /** The labels of the scores of an AI rule, which the choice score of its view adds in the form. */
    SCORE_LABELS(CheckType.AI, "ccsmix:scoreLabels", List.of(RuleValues.VALUE_LABELS));

    private final CheckType type;
    private final String mixin;
    private final List<String> keys;

    RuleGroup(CheckType type, String mixin, List<String> keys) {
        this.type = type;
        this.mixin = mixin;
        this.keys = keys;
    }

    /** The check type whose rules hold the group. */
    CheckType type() {
        return type;
    }

    /** The mixin that declares the keys of the group. */
    String mixin() {
        return mixin;
    }

    /** The keys of {@link RuleValues} that the mixin declares. */
    List<String> keys() {
        return keys;
    }

    /** True when the values hold a key of the group. */
    boolean in(Map<String, Object> values) {
        return keys.stream().anyMatch(values::containsKey);
    }

    /** The groups of a check type, or none for null. */
    static List<RuleGroup> of(CheckType type) {
        return Arrays.stream(values()).filter(group -> group.type == type).toList();
    }

    /** The group of a check type that holds a key, or null when the mixin of the check type declares it. */
    static RuleGroup of(CheckType type, String key) {
        return Arrays.stream(values()).filter(group -> group.type == type && group.keys.contains(key)).findFirst()
                .orElse(null);
    }
}
