package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.osgi.service.component.annotations.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component(service = Inspector.class)
public class EcodesignInspector implements ForeignInspector {

    static final String RULE_NODE_TYPE = "contentgovernance:ecodesignRule";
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

    static {
        SHAPES.put(PAGE_WEIGHT, ForeignShape.page(Set.of("totalBytes", "requests"), Set.of("totalBytes", "requests")));
        SHAPES.put(REQUESTS, ForeignShape.page(Set.of("requests", "max"), Set.of("requests", "max")));
        SHAPES.put(OVERSIZED_IMAGES, ForeignShape.element(Set.of("url", "natural", "displayed"), Set.of()));
        SHAPES.put(AUTOPLAY, ForeignShape.element(Set.of("html"), Set.of()));
        SHAPES.put(THIRD_PARTY, ForeignShape.page(Set.of("hosts", "max", "names"), Set.of("hosts", "max")));
        SHAPES.put(IMAGE_DIMENSIONS, ForeignShape.element(Set.of("url"), Set.of()));
        SHAPES.put(LAZY_LOADING, ForeignShape.element(Set.of("url"), Set.of()));
        SHAPES.put(DOM_SIZE, ForeignShape.page(Set.of("elements", "max"), Set.of("elements", "max")));
        SHAPES.put(HEAVY_ASSETS, ForeignShape.page(Set.of("url", "bytes", "max"), Set.of("bytes", "max")));
        SHAPES.put(WEB_FONTS, ForeignShape.page(Set.of("fonts", "max"), Set.of("fonts", "max")));
        SHAPES.put(IMAGE_FORMATS, ForeignShape.element(Set.of("url", "format"), Set.of()));
    }

    @Override
    public String ruleNodeType() {
        return RULE_NODE_TYPE;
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
    public void validate(Rule rule, Issue issue) {
        ForeignShape.validate(SHAPES, issue);
        switch (issue.checkId()) {
            case PAGE_WEIGHT -> ForeignShape.over(rule, issue, "totalBytes", "maxBytes", 1_048_576);
            case REQUESTS -> ForeignShape.over(rule, issue, "requests", "maxRequests", 70);
            case THIRD_PARTY -> ForeignShape.over(rule, issue, "hosts", "maxThirdPartyHosts", 5);
            case DOM_SIZE -> ForeignShape.over(rule, issue, "elements", "maxElements", 1500);
            case HEAVY_ASSETS -> ForeignShape.over(rule, issue, "bytes", "maxAssetBytes", 307_200);
            case WEB_FONTS -> ForeignShape.over(rule, issue, "fonts", "maxFonts", 2);
            default -> {
            }
        }
    }
}
