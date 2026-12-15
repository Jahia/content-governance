package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.inspectors.Shapes.LOCATOR_KEYS;
import static org.jahia.community.contentgovernance.inspectors.Shapes.isBlank;
import static org.jahia.community.contentgovernance.inspectors.Shapes.onlyKeys;
import static org.jahia.community.contentgovernance.inspectors.Shapes.require;

import java.util.List;
import java.util.Set;
import org.jahia.community.contentgovernance.api.BundleMessages;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class AxeInspector implements ForeignInspector {

    private static final IssueMessages MESSAGES = BundleMessages.of(AxeInspector.class, "messages.axe");

    static final Set<String> RULE_NODE_TYPES = Set.of(
            "contentgovernance:wcagARule",
            "contentgovernance:wcagAARule",
            "contentgovernance:a11yBestPracticesRule",
            "contentgovernance:seoBestPracticesRule",
            "contentgovernance:writingBestPracticesRule");
    // The 96 rules of axe-core 4.14 that content governance ships, in camelCase: image-alt is imageAlt.
    static final List<String> CHECKS = List.of(
            "imageAlt",
            "linkName",
            "areaAlt",
            "objectAlt",
            "frameTitle",
            "videoCaption",
            "noAutoplayAudio",
            "tdHasHeader",
            "emptyHeading",
            "headingOrder",
            "pAsHeading",
            "imageRedundantAlt",
            "frameTitleUnique",
            "emptyTableHeader",
            "thHasDataCells",
            "tableFakeCaption",
            "tableDuplicateName",
            "pageHasHeadingOne",
            "fieldLabel",
            "selectName",
            "buttonName",
            "inputButtonName",
            "inputImageAlt",
            "labelTitleOnly",
            "labelContentNameMismatch",
            "formFieldMultipleLabels",
            "autocompleteValid",
            "summaryName",
            "documentTitle",
            "htmlHasLang",
            "htmlLangValid",
            "validLang",
            "htmlXmlLangMismatch",
            "metaRefresh",
            "metaViewport",
            "metaViewportLarge",
            "colorContrast",
            "linkInTextBlock",
            "avoidInlineSpacing",
            "cssOrientationLock",
            "list",
            "listitem",
            "definitionList",
            "dlitem",
            "tdHeadersAttr",
            "scopeAttrValid",
            "blink",
            "marquee",
            "serverSideImageMap",
            "accesskeys",
            "ariaAllowedAttr",
            "ariaAllowedRole",
            "ariaBrailleEquivalent",
            "ariaCommandName",
            "ariaConditionalAttr",
            "ariaDeprecatedRole",
            "ariaDialogName",
            "ariaHiddenBody",
            "ariaHiddenFocus",
            "ariaInputFieldName",
            "ariaMeterName",
            "ariaProgressbarName",
            "ariaProhibitedAttr",
            "ariaRequiredAttr",
            "ariaRequiredChildren",
            "ariaRequiredParent",
            "ariaRoles",
            "ariaTabName",
            "ariaText",
            "ariaToggleFieldName",
            "ariaTooltipName",
            "ariaTreeitemName",
            "ariaValidAttrValue",
            "ariaValidAttr",
            "duplicateIdAria",
            "focusOrderSemantics",
            "nestedInteractive",
            "presentationRoleConflict",
            "scrollableRegionFocusable",
            "tabindex",
            "landmarkBannerIsTopLevel",
            "landmarkContentinfoIsTopLevel",
            "landmarkMainIsTopLevel",
            "landmarkNoDuplicateBanner",
            "landmarkNoDuplicateContentinfo",
            "landmarkNoDuplicateMain",
            "landmarkOneMain",
            "landmarkUnique",
            "region",
            "bypass",
            "skipLink",
            "roleImgAlt",
            "svgImgAlt",
            "frameTested",
            "frameFocusableContent",
            "hiddenContent");
    static final int MAX_LENGTH = 2000;
    private static final Set<String> DATA = Set.of("html");
    private static final Set<String> HEADING_ORDER_DATA = Set.of("html", "previous");

    @Override
    public Set<String> ruleNodeTypes() {
        return RULE_NODE_TYPES;
    }

    @Override
    public Scope scope() {
        return Scope.MAIN_RESOURCE;
    }

    @Override
    public List<String> checkIds() {
        return CHECKS;
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public void validate(Rule rule, Issue issue) {
        require(!isBlank(issue.target().nodeUuid()), "no node");
        require(!isBlank(issue.target().extra().get("selector")), "no selector");
        onlyKeys(issue.target().extra(), LOCATOR_KEYS, MAX_LENGTH, "target");
        onlyKeys(issue.data(), "headingOrder".equals(issue.checkId()) ? HEADING_ORDER_DATA : DATA, MAX_LENGTH, "data");
    }
}
