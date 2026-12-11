package org.jahia.community.contentgovernance.inspectors;

import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import javax.validation.Constraint;
import javax.validation.ConstraintValidator;
import javax.validation.ConstraintValidatorContext;
import javax.validation.Payload;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.decorator.validation.JCRNodeValidator;
import org.jahia.services.content.decorator.validation.JCRNodeValidatorDefinition;
import org.jahia.utils.i18n.JahiaLocaleContextHolder;
import org.osgi.service.component.annotations.Component;

@RegexpRuleValidator.ValidPattern
public class RegexpRuleValidator implements JCRNodeValidator {

    static final String PATTERN = "pattern";

    private final JCRNodeWrapper node;

    public RegexpRuleValidator(JCRNodeWrapper node) {
        this.node = node;
    }

    public JCRNodeWrapper getNode() {
        return node;
    }

    @Component(immediate = true, service = JCRNodeValidatorDefinition.class)
    public static class Definition extends JCRNodeValidatorDefinition {
        @Override
        @SuppressWarnings("rawtypes")
        public Map<String, Class> getValidators() {
            return Map.of(RegexpInspector.RULE_NODE_TYPE, RegexpRuleValidator.class);
        }
    }

    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @Constraint(validatedBy = Check.class)
    public @interface ValidPattern {
        String message() default "invalid pattern";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    public static class Check implements ConstraintValidator<ValidPattern, RegexpRuleValidator> {
        @Override
        public boolean isValid(RegexpRuleValidator rule, ConstraintValidatorContext context) {
            String error = error(rule.getNode().getPropertyAsString(PATTERN));
            if (error == null) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            // Jahia's interpolator reads a template as a key, and returns it as is when no bundle has it.
            context.buildConstraintViolationWithTemplate(message(error, JahiaLocaleContextHolder.getLocale()))
                    .addPropertyNode(PATTERN)
                    .addConstraintViolation();
            return false;
        }
    }

    static String error(String pattern) {
        if (pattern == null) {
            return null;
        }
        try {
            Pattern.compile(pattern);
            return null;
        } catch (PatternSyntaxException e) {
            return e.getMessage();
        }
    }

    static String message(String error, Locale locale) {
        ResourceBundle bundle = ResourceBundle.getBundle(
                "messages.regexp",
                locale == null ? Locale.ROOT : locale,
                RegexpRuleValidator.class.getClassLoader(),
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
        return bundle.getString("invalidPattern").replace("{error}", error);
    }
}
