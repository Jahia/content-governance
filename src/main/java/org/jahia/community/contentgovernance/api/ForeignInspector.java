package org.jahia.community.contentgovernance.api;

public non-sealed interface ForeignInspector extends Inspector {
    void validate(Rule rule, Issue issue);
}
