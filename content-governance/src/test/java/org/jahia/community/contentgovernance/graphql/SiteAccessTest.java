package org.jahia.community.contentgovernance.graphql;

import org.jahia.modules.graphql.provider.dxm.DataFetchingException;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.jcr.RepositoryException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** The gate of the settings fields: a signed-in caller who can read the site, with one answer for every refusal. */
class SiteAccessTest {

    @Test
    @DisplayName("a signed-in caller gets the site as their own session reads it")
    void site_readsTheSiteWithTheSessionOfTheCaller() {
        try (Caller caller = Caller.signedIn("jane")) {
            JCRSiteNode digitall = caller.site("digitall", "en");

            assertThat(SiteAccess.site("digitall")).isSameAs(digitall);
        }
    }

    @Test
    @DisplayName("the guest and a request with no user are refused, even on a site they could read")
    void site_refusesTheGuestAndNobody() {
        try (Caller caller = Caller.guest()) {
            caller.site("digitall", "en");

            assertThatThrownBy(() -> SiteAccess.site("digitall")).isInstanceOf(DataFetchingException.class)
                    .hasMessage(SiteAccess.DENIED);
            assertThatThrownBy(SiteAccess::signedIn).hasMessage(SiteAccess.DENIED);
        }
        try (Caller caller = Caller.nobody()) {
            caller.site("digitall", "en");

            assertThatThrownBy(() -> SiteAccess.site("digitall")).hasMessage(SiteAccess.DENIED);
        }
    }

    @ParameterizedTest(name = "\"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"../digitall", "digitall/home", "digi tall", "digitall%2F", "systemsite."})
    @DisplayName("a malformed site key is refused before any read, as a site the caller cannot read")
    void site_refusesAMalformedKeyBeforeAnyRead(String siteKey) throws RepositoryException {
        try (Caller caller = Caller.signedIn("jane")) {
            assertThatThrownBy(() -> SiteAccess.site(siteKey)).hasMessage(SiteAccess.DENIED);
            verify(caller.session(), never()).getNode(anyString());
        }
    }

    @Test
    @DisplayName("a key of 64 characters is a site key, and one of 65 is refused")
    void site_takesAKeyOf64CharactersAtMost() {
        String key = "a".repeat(64);
        try (Caller caller = Caller.signedIn("jane")) {
            JCRSiteNode site = caller.site(key, "en");
            caller.site(key + "b", "en");

            assertThat(SiteAccess.site(key)).isSameAs(site);
            assertThatThrownBy(() -> SiteAccess.site(key + "b")).hasMessage(SiteAccess.DENIED);
        }
    }

    @Test
    @DisplayName("a site that the caller cannot read and a node that is not a site get the same answer")
    void site_refusesAMissingSiteAndANodeThatIsNotASite() {
        try (Caller caller = Caller.signedIn("jane")) {
            caller.read("/sites/folder", mock(JCRNodeWrapper.class));

            assertThatThrownBy(() -> SiteAccess.site("intranet")).hasMessage(SiteAccess.DENIED);
            assertThatThrownBy(() -> SiteAccess.site("folder")).hasMessage(SiteAccess.DENIED);
        }
    }

    @Test
    @DisplayName("a failure of the repository says that the site could not be read")
    void site_reportsAFailureOfTheRepository() throws RepositoryException {
        try (Caller caller = Caller.signedIn("jane")) {
            doThrow(new RepositoryException("down")).when(caller.session()).getNode("/sites/digitall");

            assertThatThrownBy(() -> SiteAccess.site("digitall")).isInstanceOf(DataFetchingException.class)
                    .hasMessage("The site could not be read");
        }
    }
}
