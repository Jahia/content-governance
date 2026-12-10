package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;

import java.util.List;

final class ShapeInspector implements ForeignInspector {

    static final String CHECK_ID = "check";

    @Override
    public String ruleNodeType() {
        return "test:foreignRule";
    }

    @Override
    public Scope scope() {
        return Scope.MAIN_RESOURCE;
    }

    @Override
    public List<String> checkIds() {
        return List.of(CHECK_ID);
    }

    @Override
    public IssueMessages messages() {
        return (issue, locale) -> issue.checkId();
    }

    @Override
    public void validate(Rule rule, Issue issue) {
        if (!"well formed".equals(issue.data().get("shape"))) {
            throw new IllegalArgumentException("bad shape");
        }
    }
}
