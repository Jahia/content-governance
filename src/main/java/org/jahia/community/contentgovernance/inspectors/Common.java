package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.BundleMessages;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Subject;

import java.util.List;
import java.util.Locale;

final class Common {

    static final List<String> MAIN_RESOURCES = List.of("jnt:page", "jmix:mainResource");
    static final String PROBLEM = "problem";

    private Common() {
    }

    static boolean isMainResource(Subject subject) {
        return MAIN_RESOURCES.stream().anyMatch(subject::isNodeType);
    }

    static IssueMessages messages(Class<?> owner, String baseName) {
        return BundleMessages.of(owner, baseName, issue -> {
            String problem = issue.data().get(PROBLEM);
            return problem == null || problem.isEmpty() ? issue.checkId() : issue.checkId() + "." + problem;
        });
    }

    static long setting(Rule rule, String name) {
        return Long.parseLong(required(rule, name));
    }

    static boolean flag(Rule rule, String name) {
        return Boolean.parseBoolean(required(rule, name));
    }

    /** The rule loader fills in the default of the rule type, so a missing setting fails the rule. */
    private static String required(Rule rule, String name) {
        String value = rule.property(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Rule " + rule.uuid() + " has no setting " + name);
        }
        return value.strip();
    }

    static String clip(String text, int max) {
        return text.length() > max ? text.substring(0, max - 1) + "…" : text;
    }

    static String languageOf(String code) {
        if (code == null) {
            return "";
        }
        int cut = code.indexOf('_') < 0 ? code.indexOf('-') : code.indexOf('_');
        return (cut < 0 ? code : code.substring(0, cut)).toLowerCase(Locale.ROOT);
    }
}
