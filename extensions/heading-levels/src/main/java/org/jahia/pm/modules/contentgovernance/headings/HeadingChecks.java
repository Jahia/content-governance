package org.jahia.pm.modules.contentgovernance.headings;

import org.jahia.community.contentgovernance.check.spi.CheckInput;
import org.jahia.community.contentgovernance.check.spi.ContentCheck;
import org.jahia.community.contentgovernance.check.spi.Finding;
import org.jahia.community.contentgovernance.check.spi.Rule;
import org.jsoup.Jsoup;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Registers one check of Content Governance per {@link HeadingRule}, under the id of the rule. The checks of one
 * input share one parse of its HTML.
 */
@Component(immediate = true)
public class HeadingChecks {

    private static final String SHARED = "content-governance-heading-levels:found";

    private final List<ServiceRegistration<ContentCheck>> registrations = new ArrayList<>();

    // registerService takes a Dictionary, and OSGi core 7 has no FrameworkUtil.asDictionary.
    @SuppressWarnings("java:S1149")
    @Activate
    void activate(BundleContext context) {
        for (HeadingRule rule : HeadingRule.values()) {
            Hashtable<String, Object> properties = new Hashtable<>();
            properties.put(ContentCheck.ID, rule.id());
            registrations.add(context.registerService(ContentCheck.class, new Check(rule), properties));
        }
    }

    @Deactivate
    void deactivate() {
        for (ServiceRegistration<ContentCheck> registration : registrations) {
            try {
                registration.unregister();
            } catch (IllegalStateException e) {
                // The framework already removed it when the bundle stopped
            }
        }
        registrations.clear();
    }

    /** The findings of every rule of the headings on one input. */
    record AllFound(List<Headings.Found> findings) {
    }

    /** The check of one rule of the headings. */
    static final class Check implements ContentCheck {
        private final HeadingRule headingRule;

        Check(HeadingRule headingRule) {
            this.headingRule = headingRule;
        }

        @Override
        public Set<Scope> scopes() {
            return Set.of(Scope.PAGE);
        }

        @Override
        public List<Finding> check(CheckInput input, Rule rule) {
            Map<String, Object> values = Map.of(Finding.WCAG, headingRule.wcag(), Finding.SCOPE, headingRule.scope());
            return input.shared(SHARED, AllFound.class, () -> found(input)).findings().stream()
                    .filter(found -> found.rule() == headingRule)
                    .map(found -> new Finding(rule.id(), rule.severity(), found.element(), null, found.locator(), values))
                    .toList();
        }
    }

    static AllFound found(CheckInput input) {
        String html = input.text() == null ? "" : input.text();
        return new AllFound(Headings.check(Jsoup.parse(html), !input.renderedItem()));
    }
}
