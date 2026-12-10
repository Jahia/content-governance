package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;

import java.util.List;
import java.util.Map;
import java.util.Set;

final class Fixtures {

    private Fixtures() {
    }

    static Rule rule(String id, Inspector inspector, Map<String, Severity> checks,
            Map<String, List<String>> properties) {
        return new Rule(id, inspector, checks, List.of(),
                properties);
    }

    record MapSubject(String nodeUuid, String language, Set<String> types, Map<String, List<String>> properties)
            implements Subject {

        @Override
        public boolean isNodeType(String type) {
            return types.contains(type);
        }

        @Override
        public List<String> values(String name) {
            return properties.getOrDefault(name, List.of());
        }
    }

    static Subject subject(String id, Set<String> types, Map<String, List<String>> properties) {
        return new MapSubject(id, "en", types, properties);
    }

    /** Text fields that name the same properties on every subject. */
    static TextFields fields(List<String> richText, List<String> multiLine) {
        return fields(richText, multiLine, List.of());
    }

    static TextFields fields(List<String> richText, List<String> multiLine, List<String> singleLine) {
        return new TextFields() {
            @Override
            public List<String> richText(Subject subject) {
                return richText;
            }

            @Override
            public List<String> multiLine(Subject subject) {
                return multiLine;
            }

            @Override
            public List<String> singleLine(Subject subject) {
                return singleLine;
            }

            @Override
            public String title(Subject subject) {
                return titleOf(subject);
            }
        };
    }

    /** The title of a subject as {@code TextFields.DEFINITIONS} reads it, with {@code title} as the primary item. */
    static String titleOf(Subject subject) {
        if (subject.isNodeType(TextFields.MIX_TITLE)) {
            return TextFields.JCR_TITLE;
        }
        return subject.values("title").isEmpty() ? null : "title";
    }

    static Issue foreignIssue(String ruleUuid, String checkId, Map<String, String> locator, Map<String, String> data) {
        return new Issue(ruleUuid, checkId, new Target("page", null, null, locator), data);
    }
}
