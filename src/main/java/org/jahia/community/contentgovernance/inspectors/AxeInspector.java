package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.inspectors.Shapes.LOCATOR_KEYS;
import static org.jahia.community.contentgovernance.inspectors.Shapes.isBlank;
import static org.jahia.community.contentgovernance.inspectors.Shapes.onlyKeys;
import static org.jahia.community.contentgovernance.inspectors.Shapes.require;

import java.util.List;
import java.util.Set;
import org.jahia.community.contentgovernance.api.BundleMessages;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.ForeignInspector;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class AxeInspector implements ForeignInspector {

    private static final IssueMessages MESSAGES = BundleMessages.of(AxeInspector.class, "messages.axe");

    static final Set<String> GROUP_NODE_TYPES = Set.of(
            "contentgovernance:wcagA",
            "contentgovernance:wcagAA",
            "contentgovernance:a11yBestPractices",
            "contentgovernance:seoBestPractices",
            "contentgovernance:writingBestPractices");
    // Rules of axe-core 4.14, by their axe-core id.
    static final List<String> CHECKS = List.of(
            "image-alt",
            "link-name",
            "area-alt",
            "object-alt",
            "frame-title",
            "video-caption",
            "no-autoplay-audio",
            "td-has-header",
            "empty-heading",
            "heading-order",
            "p-as-heading",
            "image-redundant-alt",
            "frame-title-unique",
            "empty-table-header",
            "th-has-data-cells",
            "table-fake-caption",
            "table-duplicate-name",
            "page-has-heading-one",
            "label",
            "select-name",
            "button-name",
            "input-button-name",
            "input-image-alt",
            "label-title-only",
            "label-content-name-mismatch",
            "form-field-multiple-labels",
            "autocomplete-valid",
            "summary-name",
            "document-title",
            "html-has-lang",
            "html-lang-valid",
            "valid-lang",
            "html-xml-lang-mismatch",
            "meta-refresh",
            "meta-viewport",
            "meta-viewport-large",
            "color-contrast",
            "link-in-text-block",
            "avoid-inline-spacing",
            "css-orientation-lock",
            "list",
            "listitem",
            "definition-list",
            "dlitem",
            "td-headers-attr",
            "scope-attr-valid",
            "blink",
            "marquee",
            "server-side-image-map",
            "accesskeys",
            "aria-allowed-attr",
            "aria-allowed-role",
            "aria-braille-equivalent",
            "aria-command-name",
            "aria-conditional-attr",
            "aria-deprecated-role",
            "aria-dialog-name",
            "aria-hidden-body",
            "aria-hidden-focus",
            "aria-input-field-name",
            "aria-meter-name",
            "aria-progressbar-name",
            "aria-prohibited-attr",
            "aria-required-attr",
            "aria-required-children",
            "aria-required-parent",
            "aria-roles",
            "aria-tab-name",
            "aria-text",
            "aria-toggle-field-name",
            "aria-tooltip-name",
            "aria-treeitem-name",
            "aria-valid-attr-value",
            "aria-valid-attr",
            "duplicate-id-aria",
            "focus-order-semantics",
            "nested-interactive",
            "presentation-role-conflict",
            "scrollable-region-focusable",
            "tabindex",
            "landmark-banner-is-top-level",
            "landmark-contentinfo-is-top-level",
            "landmark-main-is-top-level",
            "landmark-no-duplicate-banner",
            "landmark-no-duplicate-contentinfo",
            "landmark-no-duplicate-main",
            "landmark-one-main",
            "landmark-unique",
            "region",
            "bypass",
            "skip-link",
            "role-img-alt",
            "svg-img-alt",
            "frame-tested",
            "frame-focusable-content",
            "hidden-content");
    static final int MAX_LENGTH = 2000;
    private static final Set<String> DATA = Set.of("html");
    private static final Set<String> HEADING_ORDER_DATA = Set.of("html", "previous");

    @Override
    public Set<String> groupNodeTypes() {
        return GROUP_NODE_TYPES;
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
    public void validate(CheckGroup group, Issue issue) {
        require(!isBlank(issue.target().nodeUuid()), "no node");
        require(!isBlank(issue.target().extra().get("selector")), "no selector");
        onlyKeys(issue.target().extra(), LOCATOR_KEYS, MAX_LENGTH, "target");
        onlyKeys(issue.data(), "heading-order".equals(issue.checkId()) ? HEADING_ORDER_DATA : DATA, MAX_LENGTH, "data");
    }
}
