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

    /** The messages of an inspector whose issues may name a problem: the key is the check, then the problem. */
    static IssueMessages messages(Class<?> owner, String baseName) {
        return BundleMessages.of(owner, baseName, issue -> {
            String problem = issue.data().get(PROBLEM);
            return problem == null || problem.isEmpty() ? issue.checkId() : issue.checkId() + "." + problem;
        });
    }

    /** A number setting of the rule, or the fallback when the rule has none. */
    static long setting(Rule rule, String name, long fallback) {
        String value = rule.property(name);
        return value == null || value.isBlank() ? fallback : Long.parseLong(value.strip());
    }

    static String clip(String text, int max) {
        return text.length() > max ? text.substring(0, max - 1) + "…" : text;
    }

    /** The language of a content language code: {@code fr} for {@code fr_CA}. */
    static String languageOf(String code) {
        if (code == null) {
            return "";
        }
        int cut = code.indexOf('_') < 0 ? code.indexOf('-') : code.indexOf('_');
        return (cut < 0 ? code : code.substring(0, cut)).toLowerCase(Locale.ROOT);
    }
}
