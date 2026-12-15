package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.CheckGroup.VALUE;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Scope;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class EcodesignInspector implements ForeignInspector {

    static final String GROUP_NODE_TYPE = "contentgovernance:ecodesign";
    static final String PAGE_WEIGHT = "pageWeight";
    static final String REQUESTS = "requests";
    static final String OVERSIZED_IMAGES = "oversizedImages";
    static final String AUTOPLAY = "autoplay";
    static final String THIRD_PARTY = "thirdParty";
    static final String IMAGE_DIMENSIONS = "imageDimensions";
    static final String LAZY_LOADING = "lazyLoading";
    static final String DOM_SIZE = "domSize";
    static final String HEAVY_ASSETS = "heavyAssets";
    static final String WEB_FONTS = "webFonts";
    static final String IMAGE_FORMATS = "imageFormats";
    private static final IssueMessages MESSAGES = Common.messages(EcodesignInspector.class, "messages.ecodesign");
    private static final Map<String, ForeignShape> SHAPES = new LinkedHashMap<>();
    private static final Map<String, Direction> NUMERIC_CHECKS = Map.of(
            PAGE_WEIGHT, Direction.MAX,
            REQUESTS, Direction.MAX,
            THIRD_PARTY, Direction.MAX,
            DOM_SIZE, Direction.MAX,
            HEAVY_ASSETS, Direction.MAX,
            WEB_FONTS, Direction.MAX);

    static {
        SHAPES.put(PAGE_WEIGHT, ForeignShape.page(Set.of(VALUE), Set.of(VALUE)));
        SHAPES.put(REQUESTS, ForeignShape.page(Set.of(VALUE), Set.of(VALUE)));
        SHAPES.put(OVERSIZED_IMAGES, ForeignShape.element(Set.of("url", "natural", "displayed"), Set.of()));
        SHAPES.put(AUTOPLAY, ForeignShape.element(Set.of("html"), Set.of()));
        SHAPES.put(THIRD_PARTY, ForeignShape.page(Set.of(VALUE, "names"), Set.of(VALUE)));
        SHAPES.put(IMAGE_DIMENSIONS, ForeignShape.element(Set.of("url"), Set.of()));
        SHAPES.put(LAZY_LOADING, ForeignShape.element(Set.of("url"), Set.of()));
        SHAPES.put(DOM_SIZE, ForeignShape.page(Set.of(VALUE), Set.of(VALUE)));
        SHAPES.put(HEAVY_ASSETS, ForeignShape.page(Set.of("url", VALUE), Set.of(VALUE)));
        SHAPES.put(WEB_FONTS, ForeignShape.page(Set.of(VALUE), Set.of(VALUE)));
        SHAPES.put(IMAGE_FORMATS, ForeignShape.element(Set.of("url", "format"), Set.of()));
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
    public Map<String, Direction> numericChecks() {
        return NUMERIC_CHECKS;
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public void validate(CheckGroup group, Issue issue) {
        ForeignShape.validate(SHAPES, issue);
        if (NUMERIC_CHECKS.containsKey(issue.checkId())) {
            ForeignShape.reported(group, issue);
        }
    }
}
