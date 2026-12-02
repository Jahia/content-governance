package org.jahia.community.contentgovernance.graphql;

import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.rules.SiteCatalogs;
import org.jahia.community.contentgovernance.settings.SiteFeatures;
import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRPropertyWrapper;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.usermanager.JahiaUser;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.quality.Strictness;

import javax.jcr.PathNotFoundException;
import javax.jcr.RepositoryException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.withSettings;

/**
 * The caller of a field of the GraphQL API, for the tests of the three GraphQL packages: who calls (a user, the
 * guest or nobody), the nodes that their own session reads, and the sites that the system session reads for the gate
 * of the features ({@link SiteFeatures#isEnabled}) and the domains of a site. {@link JCRSessionFactory} and
 * {@link JCRTemplate} are mocked while it is open, so the gate of the module runs as it does on a server.
 *
 * <p>The session of the caller answers {@link PathNotFoundException} for a path it was not given, as Jahia does for a
 * node that the caller may not read. The system session knows the sites only: no tree of the system site and no rule
 * node ({@link SiteCatalogs#withoutRuleNodes}), so the domains and the rules of a site are the ones that its modules
 * ship.</p>
 */
public final class Caller implements AutoCloseable {

    private static final String WORKSPACE = "default";

    private final MockedStatic<JCRSessionFactory> factories;
    private final MockedStatic<JCRTemplate> templates;
    private final MockedStatic<ContentRules> rules;
    private final JCRSessionFactory factory = mock(JCRSessionFactory.class, withSettings().strictness(Strictness.LENIENT));
    private final JCRSessionWrapper session = mock(JCRSessionWrapper.class, withSettings().strictness(Strictness.LENIENT).defaultAnswer(invocation -> {
        if ("getNode".equals(invocation.getMethod().getName())) {
            throw new PathNotFoundException(invocation.<String>getArgument(0));
        }
        return RETURNS_DEFAULTS.answer(invocation);
    }));
    private final JCRSessionWrapper system = mock(JCRSessionWrapper.class, withSettings().strictness(Strictness.LENIENT).defaultAnswer(RETURNS_DEEP_STUBS));

    private Caller(JahiaUser user) {
        factories = mockStatic(JCRSessionFactory.class);
        templates = mockStatic(JCRTemplate.class);
        rules = SiteCatalogs.withoutRuleNodes();
        try {
            factories.when(JCRSessionFactory::getInstance).thenReturn(factory);
            Mockito.lenient().when(factory.getCurrentUser()).thenReturn(user);
            Mockito.lenient().when(factory.getCurrentUserSession(WORKSPACE)).thenReturn(session);
            Mockito.lenient().when(factory.getCurrentUserSession(eq(WORKSPACE), any(Locale.class))).thenReturn(session);
            JCRTemplate template = lenient(JCRTemplate.class);
            templates.when(JCRTemplate::getInstance).thenReturn(template);
            Mockito.lenient().when(template.doExecuteWithSystemSessionAsUser(any(), anyString(), any(), any()))
                    .thenAnswer(invocation -> invocation.<JCRCallback<?>>getArgument(3).doInJCR(system));
        } catch (RepositoryException e) {
            close();
            throw new IllegalStateException(e);
        }
    }

    /** A signed-in user, such as an editor. */
    public static Caller signedIn(String username) {
        JahiaUser user = lenient(JahiaUser.class);
        Mockito.lenient().when(user.getName()).thenReturn(username);
        Mockito.lenient().when(user.getUsername()).thenReturn(username);
        return new Caller(user);
    }

    /** The guest of Jahia: a visitor who did not sign in. */
    public static Caller guest() {
        return signedIn("guest");
    }

    /** A request with no user at all. */
    public static Caller nobody() {
        return new Caller(null);
    }

    /** The factory of the sessions, to verify which session a field asked for. */
    public JCRSessionFactory factory() {
        return factory;
    }

    /** The session of the caller, in the default workspace, in every language. */
    public JCRSessionWrapper session() {
        return session;
    }

    /** The system session that the gate and the readers of the domains and the rules use. */
    public JCRSessionWrapper system() {
        return system;
    }

    /**
     * A site that enables the module, which the caller and the system session read at {@code /sites/<key>}. The caller
     * holds no permission on it until {@link #grant} gives one.
     *
     * @param key       the key of the site
     * @param languages the languages of the site
     * @return the site
     */
    public JCRSiteNode site(String key, String... languages) {
        return site(key, List.of(SiteFeatures.MODULE), languages);
    }

    /**
     * A site that installs these modules.
     *
     * @param key       the key of the site
     * @param modules   the modules that the site installs, which may leave the module out
     * @param languages the languages of the site
     * @return the site
     */
    public JCRSiteNode site(String key, List<String> modules, String... languages) {
        String path = "/sites/" + key;
        JCRSiteNode site = lenient(JCRSiteNode.class);
        Mockito.lenient().when(site.getSiteKey()).thenReturn(key);
        Mockito.lenient().when(site.getName()).thenReturn(key);
        Mockito.lenient().when(site.getPath()).thenReturn(path);
        Mockito.lenient().when(site.getLanguages()).thenReturn(new LinkedHashSet<>(List.of(languages)));
        Mockito.lenient().when(site.getInstalledModulesWithAllDependencies()).thenReturn(new LinkedHashSet<>(modules));
        try {
            Mockito.lenient().when(site.getResolveSite()).thenReturn(site);
            read(path, site);
            Mockito.lenient().when(system.nodeExists(path)).thenReturn(true);
            Mockito.lenient().doReturn(site).when(system).getNode(path);
        } catch (RepositoryException e) {
            throw new IllegalStateException(e);
        }
        return site;
    }

    /**
     * Gives the session of the caller a node at a path.
     *
     * @param path the path
     * @param node the node, which the caller may read
     * @return the node
     */
    public <T extends JCRNodeWrapper> T read(String path, T node) {
        try {
            Mockito.lenient().doReturn(node).when(session).getNode(path);
            Mockito.lenient().when(session.nodeExists(path)).thenReturn(true);
            Mockito.lenient().when(node.getPath()).thenReturn(path);
        } catch (RepositoryException e) {
            throw new IllegalStateException(e);
        }
        return node;
    }

    /**
     * A page under a site, which the caller reads.
     *
     * @param site the site of the page
     * @param path the path of the page
     * @return the page, of the type jnt:page, with the identifier {@code id:<path>}
     */
    public JCRNodeWrapper page(JCRSiteNode site, String path) {
        JCRNodeWrapper page = read(path, lenient(JCRNodeWrapper.class));
        try {
            Mockito.lenient().when(page.isNodeType("jnt:page")).thenReturn(true);
            Mockito.lenient().when(page.getResolveSite()).thenReturn(site);
            Mockito.lenient().when(page.getIdentifier()).thenReturn("id:" + path);
        } catch (RepositoryException e) {
            throw new IllegalStateException(e);
        }
        return page;
    }

    /**
     * Grants the caller permissions on a node.
     *
     * @param node        the node
     * @param permissions the permissions, such as jContentAccess
     */
    public static void grant(JCRNodeWrapper node, String... permissions) {
        for (String permission : permissions) {
            Mockito.lenient().when(node.hasPermission(permission)).thenReturn(true);
        }
    }

    /**
     * The layout that a site saved, as the system session reads it under {@code contents/content-governance}.
     *
     * @param siteKey the key of the site
     * @param json    the JSON of the layout, such as {@code {"off":["quality"]}}
     */
    public void layout(String siteKey, String json) {
        String folderPath = "/sites/" + siteKey + "/contents/content-governance";
        JCRNodeWrapper folder = lenient(JCRNodeWrapper.class);
        JCRPropertyWrapper property = lenient(JCRPropertyWrapper.class);
        try {
            Mockito.lenient().when(property.getString()).thenReturn(json);
            Mockito.lenient().when(folder.hasProperty("layout")).thenReturn(true);
            Mockito.lenient().when(folder.getProperty("layout")).thenReturn(property);
            Mockito.lenient().when(system.nodeExists(folderPath)).thenReturn(true);
            Mockito.lenient().doReturn(folder).when(system).getNode(folderPath);
        } catch (RepositoryException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * A mock that a test may stub for some arguments and call with others, as a node of the repository is: the
     * strict stubs of MockitoExtension would take a call with other arguments for a mistake.
     *
     * @param type the type of the mock
     * @return the mock
     */
    public static <T> T lenient(Class<T> type) {
        return mock(type, withSettings().strictness(Strictness.LENIENT));
    }

    @Override
    public void close() {
        rules.close();
        templates.close();
        factories.close();
    }
}
