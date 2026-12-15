package org.jahia.community.contentgovernance.api;

public non-sealed interface ForeignInspector extends Inspector {
    void validate(CheckGroup group, Issue issue);
}
