package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.jcr.Node;
import javax.servlet.http.HttpServletRequest;
import org.jahia.community.contentgovernance.core.PageRenderer.JcrRenderThread;
import org.jahia.community.contentgovernance.core.PageRenderer.RenderThread;
import org.jahia.community.contentgovernance.core.PageRenderer.ThreadState;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.securityfilter.PermissionService;
import org.jahia.services.securityfilter.ScopeDefinition;
import org.jahia.services.usermanager.JahiaUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PageRendererTest {

    private static final class FakeThread implements RenderThread {
        ThreadState state = new ThreadState(null, Locale.GERMAN, null, "live", "/cms/render/live", List.of());
        final List<String> events = new ArrayList<>();

        @Override
        public ThreadState get() {
            return state;
        }

        @Override
        public void set(ThreadState state) {
            this.state = state;
            events.add("set " + state.renderMode());
        }

        @Override
        public void closeAllSessions() {
            events.add("close");
        }
    }

    private static final class FakePermissions implements PermissionService {
        Collection<ScopeDefinition> scopes;
        final List<String> events = new ArrayList<>();

        @Override
        public Collection<ScopeDefinition> getAvailableScopes() {
            return List.of();
        }

        @Override
        public Collection<ScopeDefinition> getCurrentScopes() {
            return scopes;
        }

        @Override
        public void setCurrentScopes(Collection<ScopeDefinition> scopes) {
            if (scopes == null) {
                throw new IllegalArgumentException("null scopes");
            }
            this.scopes = scopes;
            events.add("set");
        }

        @Override
        public void addScopes(Collection<String> scopes, HttpServletRequest request) {}

        @Override
        public void initScopes(HttpServletRequest request) {}

        @Override
        public void resetScopes() {
            scopes = null;
            events.add("reset");
        }

        @Override
        public boolean hasPermission(Map<String, Object> query) {
            return true;
        }

        @Override
        public boolean hasPermission(String api) {
            return true;
        }

        @Override
        public boolean hasPermission(String api, Node node) {
            return true;
        }
    }

    private static final ScopeDefinition GRAPHQL = (ScopeDefinition) Proxy.newProxyInstance(
            ScopeDefinition.class.getClassLoader(),
            new Class<?>[] {ScopeDefinition.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "hashCode" -> 0;
                case "equals" -> proxy == args[0];
                default -> "graphql";
            });

    private static final ThreadState PREVIEW =
            new ThreadState(null, Locale.FRENCH, Locale.ENGLISH, PageRenderer.PREVIEW, "/cms/render", null);

    @AfterEach
    void clearThread() {
        JCRSessionFactory.getInstance().setCurrentLocale(null);
        JCRSessionFactory.getInstance().setCurrentServletPath(null);
    }

    @Test
    void theRenderRunsInThePreviewStateOfTheAuditThenTheThreadGetsItsOwnBack() throws Exception {
        FakeThread thread = new FakeThread();
        ThreadState previous = thread.state;

        ThreadState during = PageRenderer.within(thread, PREVIEW, () -> thread.state);

        assertEquals(PREVIEW, during);
        assertEquals(previous, thread.state);
        assertEquals(List.of("set preview", "set live", "close"), thread.events);
    }

    @Test
    void theServerHalfReadsAsTheContributorInPreviewThenTheThreadGetsItsOwnBack() throws Exception {
        FakeThread thread = new FakeThread();
        ThreadState previous = thread.state;
        JahiaUser alice = (JahiaUser) Proxy.newProxyInstance(
                JahiaUser.class.getClassLoader(),
                new Class<?>[] {JahiaUser.class},
                (proxy, method, args) -> method.getName().equals("equals") ? proxy == args[0] : null);

        ThreadState during = PageRenderer.asContributor(thread, alice, Locale.FRENCH, () -> thread.state);

        assertEquals(new ThreadState(alice, Locale.FRENCH, null, PageRenderer.PREVIEW, null, null), during);
        assertEquals(previous, thread.state);
        assertEquals(List.of("set preview", "set live", "close"), thread.events);
    }

    @Test
    void aFailedRenderAlsoRestoresTheThreadAndClosesItsSessions() {
        FakeThread thread = new FakeThread();
        ThreadState previous = thread.state;

        assertThrows(
                IllegalStateException.class,
                () -> PageRenderer.within(thread, PREVIEW, () -> {
                    throw new IllegalStateException("TemplateNotFoundException");
                }));

        assertEquals(previous, thread.state);
        assertEquals(List.of("set preview", "set live", "close"), thread.events);
    }

    @Test
    void theRenderStartsWithoutScopesThenTheThreadGetsItsScopesBack() throws Exception {
        FakePermissions permissions = new FakePermissions();
        permissions.scopes = List.of(GRAPHQL);
        JCRSessionFactory.getInstance().setCurrentLocale(Locale.GERMAN);

        Collection<ScopeDefinition> during =
                PageRenderer.within(new JcrRenderThread(permissions), PREVIEW, () -> permissions.scopes);

        assertNull(during);
        assertEquals(List.of(GRAPHQL), permissions.scopes);
        assertEquals(List.of("reset", "set"), permissions.events);
        assertEquals(Locale.GERMAN, JCRSessionFactory.getInstance().getCurrentLocale());
    }

    @Test
    void aFailedRenderAlsoGivesTheThreadItsScopesBack() {
        FakePermissions permissions = new FakePermissions();
        permissions.scopes = List.of(GRAPHQL);

        assertThrows(
                IllegalStateException.class,
                () -> PageRenderer.within(new JcrRenderThread(permissions), PREVIEW, () -> {
                    throw new IllegalStateException("PermissionSecurityAccessDeniedException");
                }));

        assertEquals(List.of(GRAPHQL), permissions.scopes);
        assertEquals(List.of("reset", "set"), permissions.events);
    }

    @Test
    void aThreadWithoutScopesGetsItsScopesResetAfterTheRender() throws Exception {
        FakePermissions permissions = new FakePermissions();

        PageRenderer.within(new JcrRenderThread(permissions), PREVIEW, () -> {
            permissions.setCurrentScopes(List.of(GRAPHQL));
            return null;
        });

        assertNull(permissions.scopes);
        assertEquals(List.of("reset", "set", "reset"), permissions.events);
    }
}
