package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.osgi.service.component.annotations.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

@Component(service = Inspector.class)
public class SeoMetadataInspector implements ServerInspector {

    static final String RULE_NODE_TYPE = "contentgovernance:seoMetadataRule";
    static final String TITLE_TOO_SHORT = "titleTooShort";
    static final String TITLE_TOO_LONG = "titleTooLong";
    static final String DESCRIPTION_TOO_SHORT = "descriptionTooShort";
    static final String DESCRIPTION_TOO_LONG = "descriptionTooLong";
    static final String DESCRIPTION = "jcr:description";

    private static final IssueMessages MESSAGES = Common.messages(SeoMetadataInspector.class, "messages.seoMetadata");

    private record Length(Function<Subject, String> property, String tooShort, String minSetting, long min,
            String tooLong, String maxSetting, long max) {
    }

    private final List<Length> lengths;

    public SeoMetadataInspector() {
        this(TextFields.DEFINITIONS);
    }

    SeoMetadataInspector(TextFields fields) {
        // The defaults are those of the rule type, for a rule saved before a setting existed.
        lengths = List.of(
                new Length(fields::title, TITLE_TOO_SHORT, "minTitle", 30, TITLE_TOO_LONG, "maxTitle", 60),
                new Length(SeoMetadataInspector::description, DESCRIPTION_TOO_SHORT, "minDescription", 50,
                        DESCRIPTION_TOO_LONG, "maxDescription", 160));
    }

    private static String description(Subject subject) {
        return subject.isNodeType(TextFields.MIX_TITLE) || subject.isNodeType("jmix:description") ? DESCRIPTION : null;
    }

    @Override
    public String ruleNodeType() {
        return RULE_NODE_TYPE;
    }

    @Override
    public Scope scope() {
        return Scope.MAIN_RESOURCE;
    }

    @Override
    public List<String> checkIds() {
        return List.of(TITLE_TOO_SHORT, TITLE_TOO_LONG, DESCRIPTION_TOO_SHORT, DESCRIPTION_TOO_LONG);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public List<Issue> inspect(List<Rule> rules, List<Subject> subjects) {
        List<Issue> issues = new ArrayList<>();
        for (Subject subject : subjects) {
            if (!Common.isMainResource(subject)) {
                continue;
            }
            for (Length length : lengths) {
                String property = length.property().apply(subject);
                if (property == null) {
                    continue;
                }
                String value = subject.property(property);
                int size = value == null ? 0 : value.strip().length();
                Target target = Target.property(subject.nodeUuid(), property, subject.language());
                for (Rule rule : rules) {
                    long min = Common.setting(rule, length.minSetting(), length.min());
                    long max = Common.setting(rule, length.maxSetting(), length.max());
                    if (rule.isEnabled(length.tooShort()) && size < min) {
                        issues.add(new Issue(rule.uuid(), length.tooShort(), target,
                                Map.of("length", String.valueOf(size), "min", String.valueOf(min))));
                    }
                    if (rule.isEnabled(length.tooLong()) && size > max) {
                        issues.add(new Issue(rule.uuid(), length.tooLong(), target,
                                Map.of("length", String.valueOf(size), "max", String.valueOf(max))));
                    }
                }
            }
        }
        return issues;
    }
}
