package org.jahia.community.contentgovernance.api;

import java.util.Locale;

@FunctionalInterface
public interface IssueMessages {
    String message(Issue issue, Locale locale);
}
