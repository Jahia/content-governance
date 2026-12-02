package org.jahia.community.contentgovernance.geo.util;

import org.jahia.community.contentgovernance.geo.FakeRepository;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.junit.jupiter.api.Test;

import javax.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The base a site scan fetches from. Only the parts that need no running Jahia are here: {@code forNode},
 * {@code fixContextPath} and the port of a request read {@code org.jahia.bin.Jahia} and {@code SettingsBean},
 * whose classes cannot initialise on the unit-test classpath.
 */
class PublicUrlsTest {

    private static final String BASE = "https://acme.example";

    @Test
    void aConfiguredBaseWinsWithoutItsTrailingSlashes() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en").serverName("www.acme.com");
            repo.live("/sites/acme/home", "jnt:page");
            JCRNodeWrapper home = repo.session(FakeRepository.LIVE, Locale.ENGLISH).getNode("/sites/acme/home");

            assertThat(PublicUrls.base(home, null, "https://cdn.acme.example//")).isEqualTo("https://cdn.acme.example");
        }
    }

    @Test
    void aSiteWithNoServerNameOrLocalhostLivesAtTheLocalFallback() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en");
            repo.live("/sites/acme/home", "jnt:page");
            JCRSessionWrapper live = repo.session(FakeRepository.LIVE, Locale.ENGLISH);

            assertThat(PublicUrls.base(live.getNode("/sites/acme/home"), null, "")).isEqualTo(PublicUrls.LOCAL_FALLBACK);
            repo.get(FakeRepository.LIVE, "/sites/acme").serverName("LOCALHOST");
            assertThat(PublicUrls.base(live.getNode("/sites/acme/home"), null, null)).isEqualTo(PublicUrls.LOCAL_FALLBACK);
        }
    }

    @Test
    void aSiteWithAServerNameAndNoRequestIsAssumedOnHttps() throws Exception {
        try (FakeRepository repo = new FakeRepository()) {
            repo.site("acme", "en").serverName("www.acme.com");
            repo.live("/sites/acme/home", "jnt:page");

            JCRNodeWrapper home = repo.session(FakeRepository.LIVE, Locale.ENGLISH).getNode("/sites/acme/home");

            assertThat(PublicUrls.base(home, null, "")).isEqualTo("https://www.acme.com");
        }
    }

    @Test
    void aStoredBaseIsAcceptedOnlyOnTheSiteOwnNamesOrTheLocalFallback() {
        JCRSiteNode site = mock(JCRSiteNode.class);
        when(site.getServerName()).thenReturn("www.acme.com");
        when(site.getServerNameAliases()).thenReturn(List.of("acme.com"));

        assertThat(PublicUrls.acceptsStoredBase(site, "https://acme.com/")).isTrue();
        assertThat(PublicUrls.acceptsStoredBase(site, "ftp://www.acme.com")).isFalse();
        assertThat(PublicUrls.acceptsStoredBase(site, "https://user@www.acme.com")).isFalse();
        assertThat(PublicUrls.acceptsStoredBase(site, "https://evil.example")).isFalse();
        assertThat(PublicUrls.acceptsStoredBase(site, "http://[bad")).isFalse();
        assertThat(PublicUrls.acceptsStoredBase(site, "  ")).isFalse();
        assertThat(PublicUrls.acceptsStoredBase(null, "https://acme.com")).isFalse();
    }
}
