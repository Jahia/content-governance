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
public class GeoPageInspector implements ForeignInspector {

    static final String RULE_NODE_TYPE = "contentgovernance:geoPageRule";
    static final String CONTENT_IN_INITIAL_HTML = "contentInInitialHtml";
    static final String DATE_MODIFIED = "dateModified";
    private static final IssueMessages MESSAGES = Common.messages(GeoPageInspector.class, "messages.geoPage");
    private static final Map<String, ForeignShape> SHAPES = new LinkedHashMap<>();

    static {
        SHAPES.put(CONTENT_IN_INITIAL_HTML, ForeignShape.page(Set.of("words", "min"), Set.of("words", "min")));
        SHAPES.put(DATE_MODIFIED, ForeignShape.page(Set.of(), Set.of()));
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
        if (issue.checkId().equals(CONTENT_IN_INITIAL_HTML)) {
            ForeignShape.under(rule, issue, "words", "minWords", 50);
        }
    }
}
