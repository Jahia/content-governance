package org.jahia.community.contentgovernance.core;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Collection;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.regex.Pattern;
import org.jahia.bin.Render;
import org.jahia.community.contentgovernance.api.RenderedPage;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.render.RenderContext;
import org.jahia.services.render.RenderService;
import org.jahia.services.render.Resource;
import org.jahia.services.render.SiteInfo;
import org.jahia.services.securityfilter.PermissionService;
import org.jahia.services.securityfilter.ScopeDefinition;
import org.jahia.services.usermanager.JahiaUser;
import org.jahia.utils.LanguageCodeConverters;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class PageRenderer {

    static final String WORKSPACE = "default";
    static final String PREVIEW = "preview";
    static final String NO_REQUEST = "The audit has no HTTP request to build the URLs of the page from";

    private static final Logger logger = LoggerFactory.getLogger(PageRenderer.class);
    private static final Pattern TEMP_MARKERS = Pattern.compile("<!-- jahia:temp [^>]*-->");

    record ThreadState(
            JahiaUser user,
            Locale locale,
            Locale fallbackLocale,
            String renderMode,
            String servletPath,
            Collection<ScopeDefinition> scopes) {}

    interface RenderThread {
        ThreadState get();

        void set(ThreadState state);

        void closeAllSessions();
    }

    private final RenderThread thread;

    PageRenderer(PermissionService permissions) {
        this(new JcrRenderThread(permissions));
    }

    PageRenderer(RenderThread thread) {
        this.thread = thread;
    }

    RenderedPage render(JahiaUser user, String mainResourceUuid, String language, RequestUrl url) {
        if (url == null) {
            return RenderedPage.failed(NO_REQUEST);
        }
        Locale locale = LanguageCodeConverters.languageCodeToLocale(language);
        try {
            return JCRTemplate.getInstance().doExecute(user, WORKSPACE, locale, session -> {
                JCRNodeWrapper node = session.getNodeByIdentifier(mainResourceUuid);
                JCRSiteNode site = node.getResolveSite();
                Locale fallback = site.isMixLanguagesActive()
                        ? LanguageCodeConverters.languageCodeToLocale(site.getDefaultLanguage())
                        : null;
                ThreadState state =
                        new ThreadState(user, locale, fallback, PREVIEW, Render.getRenderServletPath(), null);
                try {
                    return within(thread, state, () -> render(node, site, user, locale, url));
                } catch (Exception e) {
                    return failed(node.getPath(), e);
                }
            });
        } catch (Exception e) {
            return failed(mainResourceUuid, e);
        }
    }

    <T> T asContributor(JahiaUser user, String language, Callable<T> action) throws Exception {
        return asContributor(thread, user, LanguageCodeConverters.languageCodeToLocale(language), action);
    }

    static <T> T asContributor(RenderThread thread, JahiaUser user, Locale locale, Callable<T> action)
            throws Exception {
        return within(thread, new ThreadState(user, locale, null, PREVIEW, null, null), action);
    }

    static <T> T within(RenderThread thread, ThreadState state, Callable<T> action) throws Exception {
        ThreadState previous = thread.get();
        thread.set(state);
        try {
            return action.call();
        } finally {
            thread.set(previous);
            thread.closeAllSessions();
        }
    }

    private static RenderedPage render(
            JCRNodeWrapper node, JCRSiteNode site, JahiaUser user, Locale locale, RequestUrl url) throws Exception {
        String servletPath = Render.getRenderServletPath();
        RenderRequest http = new RenderRequest(
                url, servletPath, "/" + WORKSPACE + "/" + locale + node.getPath() + ".html", locale, user);
        RenderContext context = new RenderContext(http.request(), http.response(), user);
        context.setSite(site);
        context.setSiteInfo(new SiteInfo(site));
        context.setServletPath(servletPath);
        context.setWorkspace(WORKSPACE);
        Resource page = new Resource(node, "html", null, Resource.CONFIGURATION_PAGE);
        context.setMainResource(page);
        String html = RenderService.getInstance().render(page, context);
        if (context.getRedirect() != null) {
            return failed(node.getPath(), "the page redirects to " + context.getRedirect());
        }
        if (http.status() >= 300) {
            return failed(node.getPath(), "the page answers " + http.status());
        }
        return RenderedPage.rendered(TEMP_MARKERS.matcher(html).replaceAll(""));
    }

    private static RenderedPage failed(String page, Exception e) {
        logger.debug("The page {} could not render", page, e);
        return failed(page, e.toString());
    }

    private static RenderedPage failed(String page, String reason) {
        logger.warn("The page {} could not render: {}", page, reason);
        return RenderedPage.failed(reason);
    }

    static final class JcrRenderThread implements RenderThread {

        // The render mode thread local, which queries read to filter preview content, exists from Jahia 8.2.3.
        private static final MethodHandle GET_RENDER_MODE =
                method("getCurrentRenderMode", MethodType.methodType(String.class));
        private static final MethodHandle SET_RENDER_MODE =
                method("setCurrentRenderMode", MethodType.methodType(void.class, String.class));

        private final PermissionService permissions;

        JcrRenderThread(PermissionService permissions) {
            this.permissions = permissions;
        }

        @Override
        public ThreadState get() {
            JCRSessionFactory factory = JCRSessionFactory.getInstance();
            return new ThreadState(
                    factory.getCurrentUser(),
                    factory.getCurrentLocale(),
                    factory.getFallbackLocale(),
                    renderMode(factory),
                    factory.getCurrentServletPath(),
                    permissions.getCurrentScopes());
        }

        @Override
        public void set(ThreadState state) {
            JCRSessionFactory factory = JCRSessionFactory.getInstance();
            factory.setCurrentUser(state.user());
            factory.setCurrentLocale(state.locale());
            factory.setFallbackLocale(state.fallbackLocale());
            setRenderMode(factory, state.renderMode());
            factory.setCurrentServletPath(state.servletPath());
            if (state.scopes() == null) {
                // setCurrentScopes(null) throws.
                permissions.resetScopes();
            } else {
                permissions.setCurrentScopes(state.scopes());
            }
        }

        @Override
        public void closeAllSessions() {
            JCRSessionFactory.getInstance().closeAllSessions();
        }

        private static String renderMode(JCRSessionFactory factory) {
            if (GET_RENDER_MODE == null) {
                return null;
            }
            try {
                return (String) GET_RENDER_MODE.invoke(factory);
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }

        private static void setRenderMode(JCRSessionFactory factory, String mode) {
            if (SET_RENDER_MODE == null) {
                return;
            }
            try {
                SET_RENDER_MODE.invoke(factory, mode);
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }

        private static MethodHandle method(String name, MethodType type) {
            try {
                return MethodHandles.publicLookup().findVirtual(JCRSessionFactory.class, name, type);
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }
    }
}
