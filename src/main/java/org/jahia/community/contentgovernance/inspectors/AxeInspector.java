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
public class AxeInspector implements ForeignInspector {

    private static final IssueMessages MESSAGES = BundleMessages.of(AxeInspector.class, "messages.axe");

    static final String RULE_NODE_TYPE = "contentgovernance:axeRule";
    static final List<String> CHECKS = List.of("colorContrast", "documentTitle", "htmlHasLang", "imageAlt", "linkName");
    static final int MAX_LENGTH = 2000;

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
        return CHECKS;
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public void validate(Rule rule, Issue issue) {
        require(!isBlank(issue.target().nodeUuid()), "no node");
        require(!isBlank(issue.target().extra().get("selector")), "no selector");
        onlyKeys(issue.target().extra(), Set.of("selector"), MAX_LENGTH, "target");
        onlyKeys(issue.data(), Set.of("html"), MAX_LENGTH, "data");
    }
}
