package org.jahia.community.contentgovernance.api;

import java.util.List;

public non-sealed interface ServerInspector extends Inspector {
    List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects);

    default boolean readsRenderedPage() {
        return false;
    }
}
