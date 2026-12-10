package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.osgi.service.component.annotations.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component(service = Inspector.class)
public class PageHtmlInspector implements ForeignInspector {

    static final String RULE_NODE_TYPE = "contentgovernance:pageHtmlRule";
    static final String HEADING_H1_MULTIPLE = "headingH1Multiple";
    static final String PAGE_LANGUAGE_MISMATCH = "pageLanguageMismatch";
    private static final IssueMessages MESSAGES = Common.messages(PageHtmlInspector.class, "messages.pageHtml");
    private static final Map<String, ForeignShape> SHAPES = new LinkedHashMap<>();

    static {
        SHAPES.put(HEADING_H1_MULTIPLE, ForeignShape.element(Set.of("count", "html"), Set.of("count")));
        SHAPES.put(PAGE_LANGUAGE_MISMATCH, ForeignShape.element(Set.of("lang", "expected"), Set.of()));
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
        return List.copyOf(SHAPES.keySet());
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public void validate(Rule rule, Issue issue) {
        ForeignShape.validate(SHAPES, issue);
    }
}
