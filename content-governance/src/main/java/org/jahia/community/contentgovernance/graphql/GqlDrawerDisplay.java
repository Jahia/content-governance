package org.jahia.community.contentgovernance.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import org.jahia.community.contentgovernance.settings.DrawerDisplay;

/**
 * What the drawer shows to every editor of the server, as the cfg of the module sets it.
 */
@GraphQLName("ContentGovernanceDrawerDisplay")
@GraphQLDescription("The elements of the Content Governance drawer that the server shows to every editor")
public class GqlDrawerDisplay {

    private final DrawerDisplay.Shown shown;

    GqlDrawerDisplay(DrawerDisplay.Shown shown) {
        this.shown = shown;
    }

    /** @return whether the drawer shows "Fix first" */
    @GraphQLField
    @GraphQLDescription("Whether the drawer shows the Fix first list (SHOW_FIX_FIRST)")
    public boolean isFixFirst() {
        return shown.fixFirst();
    }

    /** @return whether the drawer shows the preview of the page */
    @GraphQLField
    @GraphQLDescription("Whether the drawer shows the preview of the page above the results of Page quality (SHOW_PREVIEW)")
    public boolean isPreview() {
        return shown.preview();
    }

    /** @return whether the GEO analysis dashboard shows its group "Can a crawler reach it" */
    @GraphQLField
    @GraphQLDescription("Whether the GEO analysis dashboard shows its group Can a crawler reach it (SHOW_GEO_REACH)")
    public boolean isGeoReach() {
        return shown.geo().reach();
    }

    /** @return whether the GEO analysis dashboard shows its group "Is what arrives usable" */
    @GraphQLField
    @GraphQLDescription("Whether the GEO analysis dashboard shows its group Is what arrives usable (SHOW_GEO_USABLE)")
    public boolean isGeoUsable() {
        return shown.geo().usable();
    }

    /** @return whether the GEO analysis dashboard shows its group "Site-level files" */
    @GraphQLField
    @GraphQLDescription("Whether the GEO analysis dashboard shows its group Site-level files (SHOW_GEO_FILES)")
    public boolean isGeoFiles() {
        return shown.geo().files();
    }

    /** @return whether Page quality shows its preview button */
    @GraphQLField
    @GraphQLDescription("Whether Page quality shows its Show preview button (SHOW_PREVIEW_BUTTON)")
    public boolean isPreviewButton() {
        return shown.previewButton();
    }

    /** @return whether Jahia health shows its page summary */
    @GraphQLField
    @GraphQLDescription("Whether Jahia health shows its Page summary (SHOW_PAGE_SUMMARY)")
    public boolean isPageSummary() {
        return shown.pageSummary();
    }
}
