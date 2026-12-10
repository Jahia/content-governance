package org.jahia.community.contentgovernance.api;

import java.util.List;

public non-sealed interface ServerInspector extends Inspector {
    List<Issue> inspect(List<Rule> rules, List<Subject> subjects);
}
