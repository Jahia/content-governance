package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.nodetypes.initializers.ChoiceListValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.jcr.RepositoryException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class CheckTypeTest {

    private static final Pattern PROPERTY = Pattern.compile("^ - (\\w+) ", Pattern.MULTILINE);

    @Test
    @DisplayName("a value names its check type, and a missing or unknown value names none")
    void of_readsTheName() {
        assertThat(CheckType.of("CODE")).isEqualTo(CheckType.CODE);
        assertThat(CheckType.of("AI")).isEqualTo(CheckType.AI);
        assertThat(CheckType.of("code")).isNull();
        assertThat(CheckType.of(null)).isNull();
    }

    @Test
    @DisplayName("a rule of before the check types takes PATTERN for pattern or no check, AI for model, and CODE for any other check")
    void ofEvaluator_followsTheCheck() {
        assertThat(CheckType.ofEvaluator("pattern")).isEqualTo(CheckType.PATTERN);
        assertThat(CheckType.ofEvaluator(null)).isEqualTo(CheckType.PATTERN);
        assertThat(CheckType.ofEvaluator("")).isEqualTo(CheckType.PATTERN);
        assertThat(CheckType.ofEvaluator("model")).isEqualTo(CheckType.AI);
        assertThat(CheckType.ofEvaluator("threshold")).isEqualTo(CheckType.CODE);
        assertThat(CheckType.ofEvaluator("axe")).isEqualTo(CheckType.CODE);
    }

    @Test
    @DisplayName("a key of a check type is on that type only, minimum is on AI and CODE, and a common key is on every rule")
    void holds_followsTheKeysOfEachType() {
        assertThat(CheckType.holds(CheckType.PATTERN, RuleValues.PATTERN)).isTrue();
        assertThat(CheckType.holds(CheckType.CODE, RuleValues.PATTERN)).isFalse();
        assertThat(CheckType.holds(CheckType.AI, RuleValues.MINIMUM)).isTrue();
        assertThat(CheckType.holds(CheckType.CODE, RuleValues.MINIMUM)).isTrue();
        assertThat(CheckType.holds(CheckType.AI, RuleValues.UNIT)).isFalse();
        assertThat(CheckType.holds(null, RuleValues.UNIT)).isFalse();
        assertThat(CheckType.holds(null, RuleValues.SEVERITY)).isTrue();
        assertThat(CheckType.holds(CheckType.AI, RuleValues.CHECK_TYPE)).isTrue();
    }

    @Test
    @DisplayName("the mixin of each check type and the mixins of its groups declare its keys, and the rule type declares none of them")
    void definitions_holdTheKeysOfEachTypeOnItsMixin() throws IOException {
        String cnd = definitions();
        for (CheckType type : CheckType.values()) {
            Set<String> declared = new LinkedHashSet<>(propertiesOf(cnd, type.mixin()));
            for (RuleGroup group : RuleGroup.of(type)) {
                assertThat(propertiesOf(cnd, group.mixin())).as(group.mixin()).containsExactlyElementsOf(group.keys());
                assertThat(declared).as(group.mixin()).doesNotContainAnyElementsOf(group.keys());
                declared.addAll(group.keys());
            }
            assertThat(declared).as(type.mixin()).containsExactlyInAnyOrderElementsOf(type.keys());
            assertThat(cnd).contains("[" + type.mixin() + "] > jmix:dynamicFieldset mixin\n extends = " + ContentRules.TYPE);
        }
        Set<String> rule = propertiesOf(cnd, ContentRules.TYPE);
        assertThat(rule).contains(RuleValues.CHECK_TYPE, RuleValues.ADVICE);
        for (CheckType type : CheckType.values()) {
            assertThat(rule).doesNotContainAnyElementsOf(type.keys());
        }
        assertThat(rule.stream().filter(key -> !List.of("source", "retired", "seedDigest", TreeSeeder.SEED_MODULE).contains(key)).toList())
                .isSubsetOf(RuleValues.KEYS);
    }

    @Test
    @DisplayName("the choicelist gives each check type with the mixin that jContent adds")
    void initializer_namesTheMixinOfEachType() throws RepositoryException {
        List<ChoiceListValue> choices = new CheckTypesInitializer().getChoiceListValues(null, null, null, null, Map.of());

        List<String> values = new ArrayList<>();
        for (ChoiceListValue choice : choices) {
            values.add(choice.getValue().getString() + " " + choice.getProperties().get(CheckTypesInitializer.ADD_MIXIN));
        }
        assertThat(values).containsExactly("PATTERN ccsmix:patternCheck", "AI ccsmix:aiCheck", "CODE ccsmix:codeCheck");
    }

    @Test
    @DisplayName("the choicelist of the view adds the mixin of the score labels to the choice score only")
    void viewInitializer_addsTheScoreLabelsToScoresOnly() throws RepositoryException {
        List<ChoiceListValue> choices = new RuleViewsInitializer().getChoiceListValues(null, null, null, null, Map.of());

        List<String> values = new ArrayList<>();
        for (ChoiceListValue choice : choices) {
            Map<String, Object> properties = choice.getProperties();
            values.add(choice.getValue().getString() + " "
                    + (properties == null ? null : properties.get(CheckTypesInitializer.ADD_MIXIN)));
        }
        assertThat(values).containsExactly("card null", "fact null", "score ccsmix:scoreLabels");
    }

    @Test
    @DisplayName("the choicelist of the kind of a pattern rule adds the mixin of the replacement to the choice replace only")
    void patternKindsInitializer_addsTheReplacementToReplaceOnly() throws RepositoryException {
        List<ChoiceListValue> choices = new PatternKindsInitializer().getChoiceListValues(null, null, null, null, Map.of());

        List<String> values = new ArrayList<>();
        for (ChoiceListValue choice : choices) {
            Map<String, Object> properties = choice.getProperties();
            values.add(choice.getValue().getString() + " "
                    + (properties == null ? null : properties.get(CheckTypesInitializer.ADD_MIXIN)));
        }
        assertThat(values).containsExactly("forbidden null", "replace ccsmix:patternReplacement", "mandatory null",
                "style null");
    }

    @Test
    @DisplayName("a group belongs to one check type, and the mixin of the check type declares a key of no group")
    void group_ofTypeAndKey() {
        assertThat(RuleGroup.of(CheckType.CODE, RuleValues.MINIMUM)).isEqualTo(RuleGroup.LIMITS);
        assertThat(RuleGroup.of(CheckType.AI, RuleValues.MINIMUM)).isNull();
        assertThat(RuleGroup.of(CheckType.AI, RuleValues.VALUE_LABELS)).isEqualTo(RuleGroup.SCORE_LABELS);
        assertThat(RuleGroup.of(CheckType.CODE, RuleValues.VALUE_LABELS)).isNull();
        assertThat(RuleGroup.of(CheckType.PATTERN)).containsExactly(RuleGroup.REPLACEMENT, RuleGroup.FORMS,
                RuleGroup.EXAMPLES, RuleGroup.DECISION);
        assertThat(RuleGroup.of(CheckType.PATTERN, RuleValues.PATTERN)).isNull();
        assertThat(RuleGroup.LIMITS.in(Map.of(RuleValues.UNIT, "characters"))).isTrue();
        assertThat(RuleGroup.LIMITS.in(Map.of(RuleValues.EVALUATOR, "axe"))).isFalse();
    }

    private static String definitions() throws IOException {
        try (InputStream in = CheckTypeTest.class.getResourceAsStream("/META-INF/definitions.cnd")) {
            assertThat(in).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The names of the properties that a type of the definitions declares, in order. */
    private static Set<String> propertiesOf(String cnd, String type) {
        int start = cnd.indexOf("[" + type + "]");
        assertThat(start).as(type).isNotNegative();
        int end = cnd.indexOf("\n\n", start);
        Matcher matcher = PROPERTY.matcher(cnd.substring(start, end < 0 ? cnd.length() : end));
        Set<String> names = new LinkedHashSet<>();
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }
}
