package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.BundleMessages;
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

@Component(service = Inspector.class)
public class MetaDescriptionLengthInspector implements ServerInspector {

    private static final IssueMessages MESSAGES =
            BundleMessages.of(MetaDescriptionLengthInspector.class, "messages.metaDescriptionLength");

    static final String RULE_NODE_TYPE = "contentgovernance:metaDescriptionLengthRule";
    static final String TOO_SHORT = "tooShort";
    static final String TOO_LONG = "tooLong";
    static final String PROPERTY = "jcr:description";
    static final List<String> MAIN_RESOURCES = List.of("jnt:page", "jmix:mainResource");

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
        return List.of(TOO_SHORT, TOO_LONG);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public List<Issue> inspect(List<Rule> rules, List<Subject> subjects) {
        List<Issue> issues = new ArrayList<>();
        for (Subject subject : subjects) {
            if (MAIN_RESOURCES.stream().noneMatch(subject::isNodeType)) {
                continue;
            }
            String description = subject.property(PROPERTY);
            int length = description == null ? 0 : description.strip().length();
            for (Rule rule : rules) {
                Long min = asLong(rule.property("min"));
                Long max = asLong(rule.property("max"));
                if (rule.isEnabled(TOO_SHORT) && min != null && length < min) {
                    issues.add(issue(rule, TOO_SHORT, subject, length, "min", min));
                }
                if (rule.isEnabled(TOO_LONG) && max != null && length > max) {
                    issues.add(issue(rule, TOO_LONG, subject, length, "max", max));
                }
            }
        }
        return issues;
    }

    private static Issue issue(Rule rule, String checkId, Subject subject, int length, String limitName,
            long limit) {
        return new Issue(rule.uuid(), checkId, Target.property(subject.nodeUuid(), PROPERTY, subject.language()),
                Map.of("length", String.valueOf(length), limitName, String.valueOf(limit)));
    }

    private static Long asLong(String value) {
        return value == null ? null : Long.valueOf(value);
    }
}
