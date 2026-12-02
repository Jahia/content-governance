package org.jahia.community.contentgovernance.geo.util;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.jahia.services.content.JCRNodeWrapper;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** The home page of a site: the page flagged as such first, the one named home after that. */
class SitePagesTest {

    private static JCRNodeWrapper site(FakeRepository repo) throws Exception {
        return repo.session(FakeRepository.LIVE, Locale.ENGLISH).getNode("/sites/acme");
    }

    @Test
    void theFlaggedPageWinsOverTheOneNamedHome() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.live("/sites/acme/files", "jnt:folder");
            repo.live("/sites/acme/home", "jnt:page");
            repo.live("/sites/acme/start", "jnt:page").prop("j:isHomePage", true);

            assertThat(SitePages.homeOf(site(repo)).getPath()).isEqualTo("/sites/acme/start");
        }
    }

    @Test
    void withNoFlagThePageNamedHomeIsTheHome() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.live("/sites/acme/other", "jnt:page").prop("j:isHomePage", false);
            repo.live("/sites/acme/home", "jnt:page");

            assertThat(SitePages.homeOf(site(repo)).getPath()).isEqualTo("/sites/acme/home");
        }
    }

    @Test
    void aSiteWithNoSuchPageOrNoSiteHasNoHome() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            // A folder named home is not a page.
            repo.live("/sites/acme/home", "jnt:folder");

            assertThat(SitePages.homeOf(site(repo))).isNull();
            assertThat(SitePages.homeOf(null)).isNull();
        }
    }
}
