package org.jahia.community.contentgovernance.api;

import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.function.Function;

public final class BundleMessages implements IssueMessages {

    private static final ResourceBundle.Control NO_DEFAULT_LOCALE =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private final String baseName;
    private final ClassLoader classLoader;
    private final Function<Issue, String> keyOf;

    private BundleMessages(String baseName, ClassLoader classLoader, Function<Issue, String> keyOf) {
        this.baseName = baseName;
        this.classLoader = classLoader;
        this.keyOf = keyOf;
    }

    public static BundleMessages of(Class<?> owner, String baseName) {
        return of(owner, baseName, Issue::checkId);
    }

    public static BundleMessages of(Class<?> owner, String baseName, Function<Issue, String> keyOf) {
        return new BundleMessages(baseName, owner.getClassLoader(), keyOf);
    }

    @Override
    public String message(Issue issue, Locale locale) {
        String key = keyOf.apply(issue);
        try {
            ResourceBundle bundle = ResourceBundle.getBundle(
                    baseName, locale == null ? Locale.ROOT : locale, classLoader, NO_DEFAULT_LOCALE);
            return fill(bundle.getString(key), issue.data());
        } catch (MissingResourceException e) {
            return key;
        }
    }

    static String fill(String template, Map<String, String> data) {
        String text = template;
        for (Map.Entry<String, String> entry : data.entrySet()) {
            text = text.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return text;
    }
}
