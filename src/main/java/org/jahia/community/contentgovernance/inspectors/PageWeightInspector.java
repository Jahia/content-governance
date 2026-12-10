package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.BundleMessages;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.osgi.service.component.annotations.Component;

import java.util.List;
import java.util.Set;

import static org.jahia.community.contentgovernance.inspectors.Shapes.isBlank;
import static org.jahia.community.contentgovernance.inspectors.Shapes.onlyKeys;
import static org.jahia.community.contentgovernance.inspectors.Shapes.require;

@Component(service = Inspector.class)
public class PageWeightInspector implements ForeignInspector {

    private static final IssueMessages MESSAGES = BundleMessages.of(PageWeightInspector.class, "messages.pageWeight");

    static final String RULE_NODE_TYPE = "contentgovernance:pageWeightRule";
    static final String TOO_HEAVY = "tooHeavy";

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
        return List.of(TOO_HEAVY);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public void validate(Rule rule, Issue issue) {
        require(!isBlank(issue.target().nodeUuid()), "no node");
        require(issue.target().extra().isEmpty(), "a page weight targets the page only");
        onlyKeys(issue.data(), Set.of("totalBytes", "requests"), 20, "data");
        long totalBytes = number(issue.data().get("totalBytes"), "totalBytes");
        require(totalBytes > Long.parseLong(rule.property("maxBytes")), "totalBytes is not over maxBytes");
        if (issue.data().containsKey("requests")) {
            number(issue.data().get("requests"), "requests");
        }
    }

    private static long number(String value, String name) {
        try {
            long number = Long.parseLong(value);
            require(number >= 0, name + " is negative");
            return number;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " is not a number");
        }
    }
}
