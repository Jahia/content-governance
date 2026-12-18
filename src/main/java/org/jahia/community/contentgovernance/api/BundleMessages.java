package org.jahia.community.contentgovernance.api;

import com.ibm.icu.text.MessageFormat;
import com.ibm.icu.text.MessagePattern;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.Set;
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
        Locale shown = locale == null ? Locale.ROOT : locale;
        try {
            ResourceBundle bundle = ResourceBundle.getBundle(baseName, shown, classLoader, NO_DEFAULT_LOCALE);
            return fill(bundle.getString(key), issue.data(), shown);
        } catch (MissingResourceException e) {
            return key;
        }
    }

    static String fill(String template, Map<String, String> data, Locale locale) {
        try {
            Set<String> numeric = numericArguments(new MessagePattern(template));
            Map<String, Object> arguments = new HashMap<>();
            data.forEach((name, value) -> arguments.put(name, numeric.contains(name) ? numberOrText(value) : value));
            return new MessageFormat(template, locale).format(arguments);
        } catch (IllegalArgumentException e) {
            return template;
        }
    }

    private static Set<String> numericArguments(MessagePattern pattern) {
        Set<String> names = new HashSet<>();
        for (int i = 0; i < pattern.countParts(); i++) {
            if (pattern.getPart(i).getType() == MessagePattern.Part.Type.ARG_START && isNumeric(pattern, i)) {
                names.add(pattern.getSubstring(pattern.getPart(i + 1)));
            }
        }
        return names;
    }

    private static boolean isNumeric(MessagePattern pattern, int argStart) {
        return switch (pattern.getPart(argStart).getArgType()) {
            case PLURAL, SELECTORDINAL, CHOICE -> true;
            case SIMPLE -> "number".equals(pattern.getSubstring(pattern.getPart(argStart + 2)));
            default -> false;
        };
    }

    private static Object numberOrText(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            return value;
        }
    }
}
