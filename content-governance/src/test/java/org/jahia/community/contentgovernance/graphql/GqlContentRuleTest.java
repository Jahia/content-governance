package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.check.CheckRegistry;
import org.jahia.community.contentgovernance.rules.ContentRule;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.rules.RuleValues;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** The fields of a rule that the analyzers of the drawer and the screens of the catalog read. */
class GqlContentRuleTest {

    private static final CheckRegistry.Status ACTIVE = new CheckRegistry.Status(true, null, null);

    private static ContentRule rule(Map<String, Object> values) {
        Map<String, Object> all = new HashMap<>(values);
        all.putIfAbsent(RuleValues.CHECK_TYPE, "CODE");
        return new ContentRule("acme.tone", "writing", "acme-tone", "moderate", false, true, "editor", null, null, null,
                null, all, null, true, 3);
    }

    @Test
    @DisplayName("a shipped rule gives its texts in the language of the call, its limits and the forms of its title")
    void shippedRule_givesItsTextsAndLimits() {
        ContentRule title = ContentRules.base().get("seo.title");
        GqlContentRule english = new GqlContentRule(title, ACTIVE, true, null, false, true, false);
        GqlContentRule french = new GqlContentRule(title, ACTIVE, true, "fr", false, true, false);

        assertThat(english.getId()).isEqualTo("seo.title");
        assertThat(english.getLabel()).isEqualTo("Title length");
        assertThat(french.getLabel()).isEqualTo("Longueur du titre");
        assertThat(english.getTitle()).extracting(GqlContentRule.TextForm::getForm, GqlContentRule.TextForm::getText)
                .containsExactly(tuple("other", "The title has {{value}} characters (keep {{min}} to {{max}})"));
        assertThat(english.getAdvice()).startsWith("Give the page a title");
        assertThat(french.getAdvice()).startsWith("Donnez à la page un titre");
        assertThat(english.getUnit()).isEqualTo("characters");
        assertThat(english.getMinimum()).isEqualTo(30.0);
        assertThat(english.getMaximum()).isEqualTo(60.0);
        assertThat(english.getSeverity()).isEqualTo("serious");
        assertThat(english.getFixer()).isEqualTo("editor");
        assertThat(english.getCheckType()).isEqualTo("CODE");
        assertThat(english.getEvaluator()).isEqualTo("threshold");
        assertThat(english.isBlocking()).isTrue();
        assertThat(english.isEnabled()).isTrue();
    }

    @Test
    @DisplayName("a rule says where its check runs and when: server and auto by default, browser and manual when it says so")
    void runtimeAndTrigger() {
        GqlContentRule plain = new GqlContentRule(rule(Map.of()), ACTIVE, false);
        GqlContentRule onDemand = new GqlContentRule(rule(Map.of(RuleValues.RUNTIME, "browser",
                RuleValues.TRIGGER, "manual", RuleValues.VIEW, "score")), ACTIVE, false);

        assertThat(plain.getRuntime()).isEqualTo("server");
        assertThat(plain.getTrigger()).isEqualTo("auto");
        assertThat(plain.getView()).isEqualTo("card");
        assertThat(onDemand.getRuntime()).isEqualTo("browser");
        assertThat(onDemand.getTrigger()).isEqualTo("manual");
        assertThat(onDemand.getView()).isEqualTo("score");
    }

    @Test
    @DisplayName("a rule with no advice gives an empty advice, never null, and no title and no label")
    void ruleWithNoTexts() {
        GqlContentRule rule = new GqlContentRule(rule(Map.of()), ACTIVE, false);

        assertThat(rule.getAdvice()).isEmpty();
        assertThat(rule.getTitle()).isEmpty();
        assertThat(rule.getLabel()).isNull();
        assertThat(rule.getValueLabels()).isEmpty();
        assertThat(rule.getOrder()).isEqualTo(3);
        assertThat(rule.getSubdomain()).isEqualTo("writing");
    }

    @Test
    @DisplayName("the title gives one text per plural form, and the labels of the values in the language of the call")
    void pluralFormsAndValueLabels() {
        GqlContentRule rule = new GqlContentRule(rule(Map.of(
                RuleValues.TITLE, "one: {{count}} long sentence\nother: {{count}} long sentences",
                RuleValues.VALUE_LABELS, "words: Words\nsentences: Sentences",
                RuleValues.TRANSLATIONS, Map.of("fr", Map.of(RuleValues.VALUE_LABELS, "words: Mots")))),
                ACTIVE, false, "fr", false, true, false);

        assertThat(rule.getTitle()).extracting(GqlContentRule.TextForm::getForm, GqlContentRule.TextForm::getText)
                .containsExactly(tuple("one", "{{count}} long sentence"), tuple("other", "{{count}} long sentences"));
        assertThat(rule.getValueLabels()).extracting(GqlContentRule.ValueLabel::getKey, GqlContentRule.ValueLabel::getLabel)
                .containsExactly(tuple("words", "Mots"), tuple("sentences", "Sentences"));
    }

    @Test
    @DisplayName("a rule whose check does not run says what is missing and which module brings it")
    void inactiveRule_saysWhatIsMissing() {
        GqlContentRule ai = new GqlContentRule(rule(Map.of()),
                new CheckRegistry.Status(false, null, "ai-assistant"), false);
        GqlContentRule code = new GqlContentRule(rule(Map.of()),
                new CheckRegistry.Status(false, "acme-tone", null), false);
        GqlContentRule unplaced = new GqlContentRule(rule(Map.of()),
                new CheckRegistry.Status(false, null, null, "acme.prices"), false);

        assertThat(ai.isActive()).isFalse();
        assertThat(ai.getNeeds()).isEqualTo("ai-assistant");
        assertThat(ai.getMissingCheck()).isNull();
        assertThat(code.getMissingCheck()).isEqualTo("acme-tone");
        assertThat(unplaced.getUnknownSubdomain()).isEqualTo("acme.prices");
        assertThat(new GqlContentRule(rule(Map.of()), ACTIVE, false).isActive()).isTrue();
    }

    @Test
    @DisplayName("the short constructor takes the switch of the rule from the rule, and says it is neither new nor a site rule")
    void shortConstructor_takesTheSwitchOfTheRule() {
        ContentRule off = new ContentRule("acme.tone", "writing", "acme-tone", "moderate", false, false, "editor", null,
                null, null, null, Map.of(RuleValues.CHECK_TYPE, "CODE"), null, true, 0);

        GqlContentRule rule = new GqlContentRule(off, ACTIVE, false);

        assertThat(rule.isSwitchedOn()).isFalse();
        assertThat(rule.isNew()).isFalse();
        assertThat(rule.isSiteRule()).isFalse();
        assertThat(new GqlContentRule(off, ACTIVE, false, null, true, true, true).isSiteRule()).isTrue();
    }
}
