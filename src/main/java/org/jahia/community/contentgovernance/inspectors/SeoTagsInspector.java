package org.jahia.community.contentgovernance.inspectors;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Scope;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class SeoTagsInspector implements ForeignInspector {

    static final String GROUP_NODE_TYPE = "contentgovernance:seoTags";
    static final String INDEXABLE = "indexable";
    static final String FOLLOW_LINKS = "followLinks";
    static final String OPEN_GRAPH = "openGraph";
    static final String CANONICAL = "canonical";
    static final String STRUCTURED_DATA = "structuredData";
    static final String STRUCTURED_DATA_VALID = "structuredDataValid";
    private static final IssueMessages MESSAGES = Common.messages(SeoTagsInspector.class, "messages.seoTags");
    private static final Map<String, ForeignShape> SHAPES = new LinkedHashMap<>();

    static {
        SHAPES.put(INDEXABLE, ForeignShape.element(Set.of("robots"), Set.of()));
        SHAPES.put(FOLLOW_LINKS, ForeignShape.element(Set.of("robots"), Set.of()));
        SHAPES.put(
                OPEN_GRAPH, ForeignShape.page(Set.of("tag", "value"), Set.of()).withProblems("missing", "relativeUrl"));
        SHAPES.put(CANONICAL, ForeignShape.page(Set.of(), Set.of()));
        SHAPES.put(STRUCTURED_DATA, ForeignShape.page(Set.of(), Set.of()));
        SHAPES.put(
                STRUCTURED_DATA_VALID,
                ForeignShape.element(Set.of("message", "type", "properties"), Set.of())
                        .withProblems("notParsed", "missingProperties"));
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
        return List.copyOf(SHAPES.keySet());
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public void validate(CheckGroup group, Issue issue) {
        ForeignShape.validate(SHAPES, issue);
    }
}
