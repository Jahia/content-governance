package org.jahia.community.contentgovernance.geo.servlet;

import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.usermanager.JahiaUser;
import org.mockito.MockedStatic;

import javax.jcr.RepositoryException;
import java.util.Locale;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * The repository as the caller of a servlet sees it: one site, {@code /sites/acme}, with one page, read through
 * the caller's own sessions in {@code default} and {@code live}, and the switches of Content Governance, all on.
 *
 * <p>The caller is the editor {@code jane}, who holds no permission on the site until a test grants one. The
 * real {@code SiteScope.require} and {@code CitationsAccess.siteOf} run against it, so a test of a servlet also
 * proves which gate the servlet goes through.</p>
 */
final class SiteFixture implements AutoCloseable {

    static final String SITE = "/sites/acme";
    static final String PAGE = "/sites/acme/home";

    final MockedStatic<JCRSessionFactory> factories = mockStatic(JCRSessionFactory.class);
    final MockedStatic<SiteFeatures> features = mockStatic(SiteFeatures.class);
    final JCRSessionFactory factory = mock(JCRSessionFactory.class);
    final JCRSessionWrapper edit = mock(JCRSessionWrapper.class);
    final JCRSessionWrapper live = mock(JCRSessionWrapper.class);
    final JCRSiteNode site = mock(JCRSiteNode.class);
    final JCRNodeWrapper page = mock(JCRNodeWrapper.class);
    final JahiaUser user = mock(JahiaUser.class);

    SiteFixture() throws RepositoryException {
        factories.when(JCRSessionFactory::getInstance).thenReturn(factory);
        when(factory.getCurrentUser()).thenReturn(user);
        when(user.getName()).thenReturn("jane");
        when(user.getUserKey()).thenReturn("/users/jane");
        when(user.getLocalPath()).thenReturn("/users/jane");
        when(factory.getCurrentUserSession(eq("default"), any(Locale.class))).thenReturn(edit);
        when(factory.getCurrentUserSession(eq("live"), any(Locale.class))).thenReturn(live);

        when(site.getPath()).thenReturn(SITE);
        when(site.getName()).thenReturn("acme");
        when(site.getSiteKey()).thenReturn("acme");
        when(site.isNodeType("jnt:virtualsite")).thenReturn(true);
        when(site.getResolveSite()).thenReturn(site);
        when(page.getPath()).thenReturn(PAGE);
        when(page.getResolveSite()).thenReturn(site);
        when(page.isNodeType("jnt:page")).thenReturn(true);
        for (JCRSessionWrapper session : new JCRSessionWrapper[] {edit, live}) {
            when(session.getNode(SITE)).thenReturn(site);
            when(session.getNode(PAGE)).thenReturn(page);
        }
        features.when(() -> SiteFeatures.isEnabled(anyString(), anyString())).thenReturn(true);
    }

    /** Gives the caller these permissions on the site. */
    SiteFixture grant(String... permissions) {
        for (String permission : permissions) {
            when(site.hasPermission(permission)).thenReturn(true);
        }
        return this;
    }

    /** Switches one feature off on the site, as its layout in Content Governance settings does. */
    SiteFixture switchOff(String feature) {
        features.when(() -> SiteFeatures.isEnabled(SITE, feature)).thenReturn(false);
        return this;
    }

    /** The anonymous visitor: Jahia names it {@code guest}. */
    SiteFixture asGuest() {
        when(user.getName()).thenReturn("guest");
        return this;
    }

    /** No user at all on the thread. */
    SiteFixture asNobody() {
        when(factory.getCurrentUser()).thenReturn(null);
        return this;
    }

    @Override
    public void close() {
        features.close();
        factories.close();
    }
}
