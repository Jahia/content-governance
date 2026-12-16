package org.jahia.community.contentgovernance.inspectors;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;

final class Fixtures {

    private Fixtures() {}

    static CheckGroup group(
            String id, Inspector inspector, Map<String, Check> checks, Map<String, List<String>> properties) {
        String nodeType =
                inspector.groupNodeTypes().stream().sorted().findFirst().orElseThrow();
        return new CheckGroup(id, nodeType, inspector, Scope.MAIN_RESOURCE, checks, properties, "domain", null);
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

    static TextFields fields(List<String> richText) {
        return subject -> richText;
    }

    static Issue foreignIssue(String groupUuid, String checkId, Map<String, String> locator, Map<String, String> data) {
        return new Issue(groupUuid, checkId, new Target("page", null, null, locator), data);
    }
}
