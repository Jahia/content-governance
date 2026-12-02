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
 * {@code choicelist[contentRulePatternKinds,resourceBundle]}: what a pattern rule finds, and the choice
 * {@value RuleFile#REPLACE} with the property {@value CheckTypesInitializer#ADD_MIXIN} that names the mixin of the
 * replacement. jContent then shows the replacement and its other forms only for a term to replace. The initializer
 * {@code resourceBundle} gives each value its label.
 */
@Component(service = ModuleChoiceListInitializer.class)
public class PatternKindsInitializer implements ModuleChoiceListInitializer {

    static final String KEY = "contentRulePatternKinds";

    private String initializerKey = KEY;

    @Override
    public List<ChoiceListValue> getChoiceListValues(ExtendedPropertyDefinition definition, String param,
                                                     List<ChoiceListValue> values, Locale locale,
                                                     Map<String, Object> context) {
        List<ChoiceListValue> choices = new ArrayList<>();
        for (String kind : RuleFile.KINDS) {
            ChoiceListValue choice = new ChoiceListValue(kind, kind);
            if (RuleFile.REPLACE.equals(kind)) {
                choice.addProperty(CheckTypesInitializer.ADD_MIXIN, RuleGroup.REPLACEMENT.mixin());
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
