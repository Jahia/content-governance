package org.jahia.community.contentgovernance.inspectors;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class TemplateLabelsInspector implements ForeignInspector {

    static final String RULE_NODE_TYPE = "contentgovernance:templateLabelsRule";
    static final String RAW_I18N_KEYS = "rawI18nKeys";
    private static final IssueMessages MESSAGES =
            Common.messages(TemplateLabelsInspector.class, "messages.templateLabels");
    private static final Map<String, ForeignShape> SHAPES = new LinkedHashMap<>();

    static {
        SHAPES.put(RAW_I18N_KEYS, ForeignShape.element(Set.of("key"), Set.of()));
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
