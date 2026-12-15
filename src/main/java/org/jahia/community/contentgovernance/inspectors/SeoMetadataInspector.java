package org.jahia.community.contentgovernance.inspectors;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class SeoMetadataInspector implements ServerInspector {

    static final String GROUP_NODE_TYPE = "contentgovernance:seoMetadata";
    static final String TITLE_TOO_SHORT = "titleTooShort";
    static final String TITLE_TOO_LONG = "titleTooLong";
    static final String DESCRIPTION_TOO_SHORT = "descriptionTooShort";
    static final String DESCRIPTION_TOO_LONG = "descriptionTooLong";
    static final String DESCRIPTION = "jcr:description";

    private static final IssueMessages MESSAGES = Common.messages(SeoMetadataInspector.class, "messages.seoMetadata");

    private record Length(
            Function<Subject, String> property,
            String tooShort,
            String minSetting,
            String tooLong,
            String maxSetting) {}

    private final List<Length> lengths;

    public SeoMetadataInspector() {
        this(TextFields.DEFINITIONS);
    }

    SeoMetadataInspector(TextFields fields) {
        lengths = List.of(
                new Length(fields::title, TITLE_TOO_SHORT, "minTitle", TITLE_TOO_LONG, "maxTitle"),
                new Length(
                        SeoMetadataInspector::description,
                        DESCRIPTION_TOO_SHORT,
                        "minDescription",
                        DESCRIPTION_TOO_LONG,
                        "maxDescription"));
    }

    private static String description(Subject subject) {
        return subject.isNodeType(TextFields.MIX_TITLE) || subject.isNodeType("jmix:description") ? DESCRIPTION : null;
    }

    @Override
    public Set<String> groupNodeTypes() {
        return Set.of(GROUP_NODE_TYPE);
    }

    @Override
    public Scope scope() {
        return Scope.MAIN_RESOURCE;
    }

    @Override
    public List<String> checkIds() {
        return List.of(TITLE_TOO_SHORT, TITLE_TOO_LONG, DESCRIPTION_TOO_SHORT, DESCRIPTION_TOO_LONG);
    }

    @Override
    public Map<String, Direction> numericChecks() {
        return Map.of(
                TITLE_TOO_SHORT, Direction.MIN,
                TITLE_TOO_LONG, Direction.MAX,
                DESCRIPTION_TOO_SHORT, Direction.MIN,
                DESCRIPTION_TOO_LONG, Direction.MAX);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
        List<Issue> issues = new ArrayList<>();
        for (Subject subject : subjects) {
            if (!Common.isMainResource(subject)) {
                continue;
            }
            for (Length length : lengths) {
                String property = length.property().apply(subject);
                if (property == null) {
                    continue;
                }
                String value = subject.property(property);
                int size = value == null ? 0 : value.strip().length();
                Target target = Target.property(subject.nodeUuid(), property, subject.language());
                for (CheckGroup group : groups) {
                    long min = Common.setting(group, length.minSetting());
                    long max = Common.setting(group, length.maxSetting());
                    if (group.isEnabled(length.tooShort()) && size < min) {
                        issues.add(new Issue(
                                group.uuid(),
                                length.tooShort(),
                                target,
                                Map.of("length", String.valueOf(size), "min", String.valueOf(min))));
                    }
                    if (group.isEnabled(length.tooLong()) && size > max) {
                        issues.add(new Issue(
                                group.uuid(),
                                length.tooLong(),
                                target,
                                Map.of("length", String.valueOf(size), "max", String.valueOf(max))));
                    }
                }
            }
        }
        return issues;
    }
}
