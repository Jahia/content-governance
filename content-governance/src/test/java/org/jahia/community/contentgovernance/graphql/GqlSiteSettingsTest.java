package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What the drawer and the settings screen read of a site: whether it enables the module, who may edit, what is off. */
class GqlSiteSettingsTest {

    @Test
    @DisplayName("a site that enables the module lists what its layout switches off, and an editor may not change it")
    void settings_ofASiteThatEnablesTheModule() {
        try (Caller caller = Caller.signedIn("jane")) {
            JCRSiteNode site = caller.site("digitall", "en");
            caller.layout("digitall", "{\"off\":[\"geo.citations\"]}");

            GqlSiteSettings settings = GqlSiteSettings.of(site);

            assertThat(settings.getSiteKey()).isEqualTo("digitall");
            assertThat(settings.isModuleEnabled()).isTrue();
            assertThat(settings.isCanEdit()).as("without site-admin").isFalse();
            assertThat(settings.getDisabled()).startsWith("geo.citations");
        }
    }

    @Test
    @DisplayName("a site administrator may change the settings of a site that enables the module, and only of such a site")
    void canEdit_needsSiteAdminAndTheModule() {
        try (Caller caller = Caller.signedIn("jane")) {
            JCRSiteNode digitall = caller.site("digitall", "en");
            JCRSiteNode other = caller.site("other", List.of("another-module"), "en");
            Caller.grant(digitall, SiteFeatures.SETTINGS_PERMISSION);
            Caller.grant(other, SiteFeatures.SETTINGS_PERMISSION);

            assertThat(GqlSiteSettings.of(digitall).isCanEdit()).isTrue();
            GqlSiteSettings disabled = GqlSiteSettings.of(other);
            assertThat(disabled.isModuleEnabled()).isFalse();
            assertThat(disabled.isCanEdit()).isFalse();
        }
    }

    @Test
    @DisplayName("a site with no layout lists only what is off by default")
    void disabled_ofASiteWithNoLayout() {
        try (Caller caller = Caller.signedIn("jane")) {
            JCRSiteNode site = caller.site("digitall", "en");

            assertThat(GqlSiteSettings.of(site).getDisabled())
                    .doesNotContain("quality", "geo", "compliance", "seo", "geo.citations");
        }
    }
}
