package org.jahia.community.contentgovernance.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import org.jahia.services.content.nodetypes.ExtendedPropertyDefinition;
import org.jahia.services.content.nodetypes.initializers.ChoiceListValue;
import org.jahia.services.content.nodetypes.initializers.ModuleChoiceListInitializer;
import org.osgi.service.component.annotations.Component;

@Component(service = ModuleChoiceListInitializer.class, immediate = true)
public class SeverityChoiceList implements ModuleChoiceListInitializer {

    static final String KEY = "contentGovernanceSeverity";
    static final List<String> VALUES = List.of("major", "minor", "disabled");

    private static final ResourceBundle.Control NO_DEFAULT_LOCALE =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    @Override
    public List<ChoiceListValue> getChoiceListValues(
            ExtendedPropertyDefinition definition,
            String param,
            List<ChoiceListValue> values,
            Locale locale,
            Map<String, Object> context) {
        List<ChoiceListValue> choices = new ArrayList<>();
        for (String value : VALUES) {
            choices.add(new ChoiceListValue(label(value, locale), value));
        }
        return choices;
    }

    static String label(String value, Locale locale) {
        try {
            return ResourceBundle.getBundle(
                            "messages.severity",
                            locale == null ? Locale.ROOT : locale,
                            SeverityChoiceList.class.getClassLoader(),
                            NO_DEFAULT_LOCALE)
                    .getString(value);
        } catch (MissingResourceException e) {
            return value;
        }
    }

    @Override
    public void setKey(String key) {
        // The key is fixed: the CND names it.
    }

    @Override
    public String getKey() {
        return KEY;
    }
}
