package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.BundleMessages;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.utils.LanguageCodeConverters;

final class Common {

    static final String PROBLEM = "problem";

    private Common() {}

    static IssueMessages messages(Class<?> owner, String baseName) {
        return BundleMessages.of(owner, baseName, issue -> {
            String problem = issue.data().get(PROBLEM);
            return problem == null || problem.isEmpty() ? issue.checkId() : issue.checkId() + "." + problem;
        });
    }

    static boolean flag(CheckGroup group, String name) {
        return Boolean.parseBoolean(required(group, name));
    }

    /** The group loader fills in the default of the group type, so a missing setting fails the group. */
    private static String required(CheckGroup group, String name) {
        String value = group.property(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("CheckGroup " + group.uuid() + " has no setting " + name);
        }
        return value.strip();
    }

    static String clip(String text, int max) {
        return text.length() > max ? text.substring(0, max - 1) + "…" : text;
    }

    static String languageOf(String code) {
        return code == null
                ? ""
                : LanguageCodeConverters.languageCodeToLocale(code).getLanguage();
    }
}
