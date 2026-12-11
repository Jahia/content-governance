package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.nodetypes.ExtendedPropertyDefinition;
import org.jahia.services.content.nodetypes.initializers.ChoiceListValue;
import org.jahia.services.content.nodetypes.initializers.ModuleChoiceListInitializer;
import org.osgi.service.component.annotations.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code choicelist[contentRuleViews,resourceBundle]}: each view of the result of an AI rule, and the choice
 * {@value ContentRule#SCORE} with the property {@value CheckTypesInitializer#ADD_MIXIN} that names the mixin of the
 * labels of the scores. jContent then shows the field Value labels only when the editor picks Scores. The initializer
 * {@code resourceBundle} gives each value its label.
 */
@Component(service = ModuleChoiceListInitializer.class)
public class RuleViewsInitializer implements ModuleChoiceListInitializer {

    static final String KEY = "contentRuleViews";

    private String initializerKey = KEY;

    @Override
    public List<ChoiceListValue> getChoiceListValues(ExtendedPropertyDefinition definition, String param,
                                                     List<ChoiceListValue> values, Locale locale,
                                                     Map<String, Object> context) {
        List<ChoiceListValue> choices = new ArrayList<>();
        for (String view : ContentRule.VIEWS) {
            ChoiceListValue choice = new ChoiceListValue(view, view);
            if (ContentRule.SCORE.equals(view)) {
                choice.addProperty(CheckTypesInitializer.ADD_MIXIN, RuleGroup.SCORE_LABELS.mixin());
            }
            choices.add(choice);
        }
        return choices;
    }

    @Override
    public void setKey(String key) {
        this.initializerKey = key;
    }

    @Override
    public String getKey() {
        return initializerKey;
    }
}
