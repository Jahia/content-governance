package org.jahia.community.contentgovernance.compliance.service.internal;

import org.jahia.community.contentgovernance.check.CheckRegistry;
import org.jahia.community.contentgovernance.compliance.model.ComplianceReport;
import org.jahia.community.contentgovernance.compliance.model.Glossary;
import org.jahia.community.contentgovernance.compliance.model.ScanStatus;
import org.jahia.community.contentgovernance.compliance.model.SiteComplianceReport;
import org.jahia.community.contentgovernance.rules.ContentRules;
import org.jahia.community.contentgovernance.rules.RuleValues;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRPropertyWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRStoreProvider;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.JCRWorkspaceWrapper;
import org.jahia.services.content.QueryManagerWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.query.QueryResultAdapter;
import org.jahia.services.query.QueryResultWrapper;
import org.jahia.services.query.QueryResultWrapperImpl;
import org.jahia.services.query.QueryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import javax.jcr.ItemNotFoundException;
import javax.jcr.PathNotFoundException;
import javax.jcr.PropertyIterator;
import javax.jcr.PropertyType;
import javax.jcr.RepositoryException;
import javax.jcr.query.QueryResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The Compliance scan of a page and of a site, on a repository in memory: which nodes it reads, in which order, and the
 * reports that the drawer and the dashboard read when no text breaks a rule.
 *
 * <p>The scan reads a text through the property definitions of Jahia and names the type of a node through
 * {@code ExtendedNodeType}: neither can be loaded here without Jackrabbit, so the nodes hold no text.
 * {@link ScanLimitsTest} and {@link ValueFindingsTest} cover the issues of a text.</p>
 */
class ComplianceScanServiceImplTest {

    private static final String LEGAL = "/sites/acme/contents/compliance-glossaries/legal";
    private static final ContentRules RULES = ContentRules.base()
            .with(RuleValues.toRule(Map.of(RuleValues.RULE_ID, "compliance.click-here", RuleValues.KIND, "replace",
                    RuleValues.PATTERN, "click here", RuleValues.REPLACEMENT, "select", RuleValues.SEVERITY, "serious",
                    RuleValues.RULE_LANGUAGE, "en")).inFolder(LEGAL))
            .with(RuleValues.toRule(Map.of(RuleValues.RULE_ID, "compliance.guaranteed", RuleValues.PATTERN, "guaranteed",
                    RuleValues.RULE_LANGUAGE, "en")).inFolder(LEGAL));

    private MockedStatic<JCRTemplate> templates;
    private Repository repository;
    private ComplianceScanServiceImpl service;

    @BeforeEach
    void readTheRulesOfTheSite() throws RepositoryException {
        // ContentRules reads the rules of the site with a system session
        JCRTemplate template = mock(JCRTemplate.class);
        templates = mockStatic(JCRTemplate.class);
        templates.when(JCRTemplate::getInstance).thenReturn(template);
        doReturn(RULES).when(template).doExecuteWithSystemSessionAsUser(any(), eq("default"), any(), any());
        repository = new Repository(Locale.ENGLISH);
        service = new ComplianceScanServiceImpl(new CheckRegistry());
    }

    @AfterEach
    void closeTemplates() {
        templates.close();
    }

    /**
     * The site acme: a home page with a header and a main area, and the page about under it, with its own main area,
     * a reference to a shared text, a broken reference, a sub-page, a rule node and system children.
     */
    private Fake about() {
        Fake home = repository.site.add("home", "jnt:page");
        repository.home = home;
        home.add("header", "jnt:contentList", "jmix:list").add("banner", "jnt:text");
        // The page has its own main area, which hides the one of the home page
        home.add("main", "jnt:contentList", "jmix:list").add("welcome", "jnt:text");
        home.add("j:acl", "jnt:acl", "jmix:list");
        Fake about = home.add("about", "jnt:page");
        Fake main = about.add("main", "jnt:contentList", "jmix:list");
        main.add("intro", "jnt:text");
        main.add("j:translation_en", "jnt:translation");
        main.add("vanity", "jnt:vanityUrls");
        main.add("sub", "jnt:page");
        main.add("rule", ContentRules.TYPE);
        main.add("glossary", "ccs:glossary");
        Fake shared = repository.site.add("contents", "jnt:contentFolder").add("shared", "jnt:text");
        main.add("ref", "jnt:contentReference", "jmix:nodeReference").reference(shared);
        main.add("broken", "jnt:contentReference", "jmix:nodeReference").reference(null);
        return about;
    }

    @Test
    @DisplayName("the scan of a page reads the page, its sub-content, the content it references and the areas it shows from its ancestors")
    void scan_readsThePageItsReferencesAndItsAncestorAreas() throws RepositoryException {
        Fake about = about();

        ComplianceReport report = service.scan(about.node, Locale.ENGLISH, null);

        // The system children, the sub-page, the rule nodes, the main area of the home page (hidden by the page's own)
        // and its access list are not read
        assertThat(repository.walked).containsExactly("/sites/acme/home/about", "/sites/acme/home/about/main",
                "/sites/acme/home/about/main/intro", "/sites/acme/home/about/main/ref", "/sites/acme/contents/shared",
                "/sites/acme/home/about/main/broken", "/sites/acme/home/header", "/sites/acme/home/header/banner");
        assertThat(report.scannedContents()).isEqualTo(8);
        assertThat(report).extracting(ComplianceReport::pagePath, ComplianceReport::language, ComplianceReport::status,
                ComplianceReport::truncated, ComplianceReport::issues)
                .containsExactly("/sites/acme/home/about", "en", ScanStatus.SAFE, false, List.of());
        // The folder that the editor cannot read is named by its path
        assertThat(report.glossaries()).containsExactly(new Glossary(LEGAL, null, "legal", 2));
    }

    @Test
    @DisplayName("the contents that the edit frame shows are read after the page, but a page, a path under the page and an unreadable path")
    void scan_readsTheRenderedContentsOutsideThePage() throws RepositoryException {
        Fake about = about();
        repository.site.child("contents").add("promo", "jnt:text");
        repository.home.add("news", "jnt:page");

        ComplianceReport report = service.scan(about.node, Locale.ENGLISH, List.of("/sites/acme/contents/promo",
                "/sites/acme/home/news", "/sites/acme/missing", "/sites/acme/home/about/main/intro", "/sites/other/x",
                "/sites/acme/contents/shared"));

        // The shared text was read through the reference already: each node is read once
        assertThat(repository.walked).endsWith("/sites/acme/home/header/banner", "/sites/acme/contents/promo");
        assertThat(report.scannedContents()).isEqualTo(9);
    }

    @Test
    @DisplayName("the home page shows no area of an ancestor, and its own areas are its sub-content")
    void scan_homePage_readsNoAncestorArea() throws RepositoryException {
        about();

        service.scan(repository.home.node, Locale.ENGLISH, null);

        assertThat(repository.walked).containsExactly("/sites/acme/home", "/sites/acme/home/header",
                "/sites/acme/home/header/banner", "/sites/acme/home/main", "/sites/acme/home/main/welcome");
    }

    @Test
    @DisplayName("the climb to the areas of the ancestors stops at an ancestor that the editor cannot read")
    void scan_stopsAtAnUnreadableAncestor() throws RepositoryException {
        Fake about = about();
        repository.unreadableParentOf = "/sites/acme/home/about/main";
        Fake deep = about.child("main").add("deep", "jnt:page");

        service.scan(deep.node, Locale.ENGLISH, null);

        assertThat(repository.walked).containsExactly("/sites/acme/home/about/main/deep");
    }

    @Test
    @DisplayName("a property that holds no string, such as a number, a date or a reference, is never read")
    void scan_readsNoPropertyOfAnotherType() throws RepositoryException {
        Fake home = repository.site.add("home", "jnt:page");
        repository.home = home;
        List<JCRPropertyWrapper> others = List.of(home.property("count", PropertyType.LONG),
                home.property("published", PropertyType.DATE), home.property("image", PropertyType.WEAKREFERENCE));

        ComplianceReport report = service.scan(home.node, Locale.ENGLISH, List.of());

        for (JCRPropertyWrapper other : others) {
            verify(other, never()).getDefinition();
            verify(other, never()).getValue();
            verify(other, never()).getValues();
        }
        assertThat(report.status()).isEqualTo(ScanStatus.SAFE);
        assertThat(report.scannedContents()).isEqualTo(1);
    }

    @Test
    @DisplayName("a language with no rule reads nothing and says that no glossary applies")
    void scan_noRuleOfTheLanguage_readsNothing() throws RepositoryException {
        repository = new Repository(Locale.GERMAN);
        Fake about = about();

        ComplianceReport report = service.scan(about.node, Locale.GERMAN, null);

        assertThat(report).isEqualTo(new ComplianceReport("/sites/acme/home/about", "de", ScanStatus.NO_GLOSSARY, 0, false,
                List.of(), List.of()));
        assertThat(repository.walked).isEmpty();
    }

    @Test
    @DisplayName("the scan of a site reads each page in path order, then each content item of the content folders")
    void scanSite_readsEachPageThenEachContentItem() throws RepositoryException {
        about();
        Fake contents = repository.site.child("contents");
        contents.add("news", "jnt:contentFolder").add("item", "jnt:news");
        contents.add("j:acl", "jnt:acl");
        contents.add("compliance-glossaries", "jnt:contentFolder").add("legal", "jnt:contentFolder")
                .add("term", ContentRules.TYPE);

        SiteComplianceReport report = service.scanSite(repository.site(), Locale.ENGLISH);

        // A site scan follows no reference: the shared text is a location of its own. A page is read once, as its own
        // location, and never as the sub-content of another page.
        assertThat(repository.walked).containsExactly(
                "/sites/acme/home", "/sites/acme/home/header", "/sites/acme/home/header/banner", "/sites/acme/home/main",
                "/sites/acme/home/main/welcome",
                "/sites/acme/home/about", "/sites/acme/home/about/main", "/sites/acme/home/about/main/intro",
                "/sites/acme/home/about/main/ref", "/sites/acme/home/about/main/broken",
                "/sites/acme/home/about/main/sub",
                "/sites/acme/contents/shared", "/sites/acme/contents/news/item");
        assertThat(report).extracting(SiteComplianceReport::siteKey, SiteComplianceReport::language,
                SiteComplianceReport::status, SiteComplianceReport::scannedPages, SiteComplianceReport::scannedContents,
                SiteComplianceReport::skippedLocations, SiteComplianceReport::truncated, SiteComplianceReport::locations,
                SiteComplianceReport::terms)
                .containsExactly("acme", "en", ScanStatus.SAFE, 3, 13, 0, false, List.of(), List.of());
        // The folder of the rules exists here: the scan names it with its identifier
        assertThat(report.glossaries()).extracting(Glossary::path, Glossary::uuid, Glossary::termCount)
                .containsExactly(tuple(LEGAL, "id:" + LEGAL, 2));
    }

    @Test
    @DisplayName("a location that cannot be read is counted as skipped, and the scan of the site goes on")
    void scanSite_skipsAnUnreadableLocation() throws RepositoryException {
        Fake home = repository.site.add("home", "jnt:page");
        repository.home = home;
        Fake contents = repository.site.add("contents", "jnt:contentFolder");
        contents.add("broken", "jnt:text").unreadable();
        contents.add("fine", "jnt:text");

        SiteComplianceReport report = service.scanSite(repository.site(), Locale.ENGLISH);

        assertThat(report.skippedLocations()).isEqualTo(1);
        assertThat(repository.walked).containsExactly("/sites/acme/home", "/sites/acme/contents/broken",
                "/sites/acme/contents/fine");
        assertThat(report.status()).isEqualTo(ScanStatus.SAFE);
    }

    @Test
    @DisplayName("a site with no content folder reads its pages only")
    void scanSite_noContentFolder_readsThePages() throws RepositoryException {
        repository.home = repository.site.add("home", "jnt:page");

        SiteComplianceReport report = service.scanSite(repository.site(), Locale.ENGLISH);

        assertThat(report.scannedPages()).isEqualTo(1);
        assertThat(report.scannedContents()).isEqualTo(1);
        assertThat(report.locations()).isEmpty();
    }

    @Test
    @DisplayName("a site scan in a language with no rule reads no page")
    void scanSite_noRuleOfTheLanguage_readsNothing() throws RepositoryException {
        repository = new Repository(Locale.GERMAN);
        about();

        SiteComplianceReport report = service.scanSite(repository.site(), Locale.GERMAN);

        assertThat(report).isEqualTo(new SiteComplianceReport("acme", "de", ScanStatus.NO_GLOSSARY, 0, 0, 0, false, List.of(),
                List.of(), List.of()));
        assertThat(repository.walked).isEmpty();
    }

    /**
     * The site /sites/acme in memory, read by a session in one language. A session reads a node by path and runs the
     * query of the pages of the site. It records the nodes whose properties the scan reads.
     */
    private static final class Repository {

        final Fake site;
        final JCRSessionWrapper session;
        final List<String> walked = new ArrayList<>();
        Fake home;
        /** The path of a node whose parent the session cannot read, or null. */
        String unreadableParentOf;

        Repository(Locale locale) {
            QueryManagerWrapper queryManager = mock(QueryManagerWrapper.class, invocation ->
                    "createQuery".equals(invocation.getMethod().getName())
                            ? pages(invocation.getArgument(0)) : RETURNS_DEFAULTS.answer(invocation));
            JCRWorkspaceWrapper workspace = mock(JCRWorkspaceWrapper.class, invocation ->
                    "getQueryManager".equals(invocation.getMethod().getName()) ? queryManager : RETURNS_DEFAULTS.answer(invocation));
            session = mock(JCRSessionWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
                case "getNode" -> find(invocation.getArgument(0)).node;
                case "nodeExists" -> exists(invocation.getArgument(0));
                case "getWorkspace" -> workspace;
                case "getLocale" -> locale;
                default -> RETURNS_DEFAULTS.answer(invocation);
            });
            site = new Fake(this, null, "acme");
        }

        JCRSiteNode site() {
            return site.siteNode;
        }

        private boolean exists(String path) {
            try {
                find(path);
                return true;
            } catch (PathNotFoundException e) {
                return false;
            }
        }

        Fake find(String path) throws PathNotFoundException {
            if (!path.startsWith("/sites/acme")) {
                throw new PathNotFoundException(path);
            }
            Fake node = site;
            for (String name : path.substring("/sites/acme".length()).split("/")) {
                if (!name.isEmpty()) {
                    node = node == null ? null : node.child(name);
                }
            }
            if (node == null) {
                throw new PathNotFoundException(path);
            }
            return node;
        }

        /** The query of the pages under the site. Its result is the one of Jahia, around a JCR result. */
        private QueryWrapper pages(String statement) {
            assertThat(statement).isEqualTo("SELECT * FROM [jnt:page] AS p WHERE ISDESCENDANTNODE(p, '/sites/acme')");
            List<JCRNodeWrapper> pages = new ArrayList<>();
            site.descendants("jnt:page", pages);
            // The query gives the pages in no order: the scan sorts them by path
            Collections.reverse(pages);
            QueryResult found = mock(QueryResult.class, invocation -> switch (invocation.getMethod().getName()) {
                case "getSelectorNames" -> new String[0];
                case "getNodes" -> iterator(pages);
                default -> RETURNS_DEFAULTS.answer(invocation);
            });
            // The store provider gives each node back as it is: a fake node is a JCRNodeWrapper already
            JCRStoreProvider provider = mock(JCRStoreProvider.class, invocation ->
                    "getNodeWrapper".equals(invocation.getMethod().getName())
                            ? invocation.getArgument(0) : RETURNS_DEFAULTS.answer(invocation));
            QueryResultWrapper result = QueryResultWrapperImpl.wrap(
                    List.of(new QueryResultAdapter(found, provider, session)), Long.MAX_VALUE);
            return mock(QueryWrapper.class, invocation ->
                    "execute".equals(invocation.getMethod().getName()) ? result : RETURNS_DEFAULTS.answer(invocation));
        }
    }

    /** A node in memory: a mock of JCRNodeWrapper reads its types, its text properties and its child nodes. */
    private static final class Fake implements Answer<Object> {

        private final Repository repository;
        private final Fake parent;
        private final String name;
        private final Set<String> types;
        private final Map<String, JCRPropertyWrapper> properties = new LinkedHashMap<>();
        private final List<Fake> children = new ArrayList<>();
        final JCRNodeWrapper node;
        final JCRSiteNode siteNode;
        private Fake target;
        private boolean reference;
        private boolean unreadable;

        Fake(Repository repository, Fake parent, String name, String... types) {
            this.repository = repository;
            this.parent = parent;
            this.name = name;
            this.types = Set.of(types);
            if (parent == null) {
                siteNode = mock(JCRSiteNode.class, this);
                node = siteNode;
            } else {
                siteNode = null;
                node = mock(JCRNodeWrapper.class, this);
            }
        }

        Fake add(String childName, String... childTypes) {
            Fake child = new Fake(repository, this, childName, childTypes);
            children.add(child);
            return child;
        }

        Fake child(String childName) {
            return children.stream().filter(child -> child.name.equals(childName)).findFirst().orElse(null);
        }

        /**
         * Adds a property of another type than string. A string property needs the definitions of Jahia, which cannot
         * be loaded here without Jackrabbit.
         */
        JCRPropertyWrapper property(String property, int propertyType) {
            JCRPropertyWrapper wrapper = mock(JCRPropertyWrapper.class);
            try {
                when(wrapper.getName()).thenReturn(property);
                when(wrapper.getType()).thenReturn(propertyType);
            } catch (RepositoryException e) {
                throw new IllegalStateException(e);
            }
            properties.put(property, wrapper);
            return wrapper;
        }

        /** Points the j:node of this content reference to the target, or to a node that the session cannot read. */
        void reference(Fake target) {
            this.reference = true;
            this.target = target;
        }

        /** The properties of this node cannot be read, as with a type whose definition is missing. */
        void unreadable() {
            this.unreadable = true;
        }

        void descendants(String nodeType, List<JCRNodeWrapper> out) {
            for (Fake child : children) {
                if (child.types.contains(nodeType)) {
                    out.add(child.node);
                }
                child.descendants(nodeType, out);
            }
        }

        private String path() {
            return parent == null ? "/sites/" + name : parent.path() + "/" + name;
        }

        private JCRPropertyWrapper referenceProperty() throws RepositoryException {
            JCRPropertyWrapper property = mock(JCRPropertyWrapper.class);
            if (target == null) {
                when(property.getNode()).thenThrow(new ItemNotFoundException("not readable"));
            } else {
                when(property.getNode()).thenReturn(target.node);
            }
            return property;
        }

        private PropertyIterator readProperties() throws RepositoryException {
            repository.walked.add(path());
            if (unreadable) {
                throw new RepositoryException("no definition");
            }
            return properties(new ArrayList<>(properties.values()));
        }

        private JCRNodeWrapper readParent() throws RepositoryException {
            if (path().equals(repository.unreadableParentOf)) {
                throw new ItemNotFoundException("not readable");
            }
            return parent == null ? null : parent.node;
        }

        @Override
        public Object answer(InvocationOnMock invocation) throws Throwable {
            Object[] args = invocation.getArguments();
            return switch (invocation.getMethod().getName()) {
                case "getName", "getDisplayableName" -> name;
                case "getPath", "toString" -> path();
                case "getIdentifier" -> "id:" + path();
                case "getSiteKey" -> name;
                case "getHome" -> repository.home == null ? null : repository.home.node;
                case "getResolveSite" -> repository.site();
                case "getSession" -> repository.session;
                case "getParent" -> readParent();
                case "isNodeType" -> types.contains((String) args[0]);
                case "getNodes" -> iterator(children.stream().map(child -> child.node).toList());
                case "hasNode" -> child((String) args[0]) != null;
                case "getProperties" -> readProperties();
                case "hasProperty" -> reference && "j:node".equals(args[0]);
                case "getProperty" -> referenceProperty();
                default -> RETURNS_DEFAULTS.answer(invocation);
            };
        }
    }

    private static PropertyIterator properties(List<JCRPropertyWrapper> properties) {
        Iterator<JCRPropertyWrapper> items = properties.iterator();
        return mock(PropertyIterator.class, invocation -> switch (invocation.getMethod().getName()) {
            case "hasNext" -> items.hasNext();
            case "next", "nextProperty" -> items.next();
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
    }

    /** An iterator over a copy of the nodes, as a for loop and a while loop read it. */
    private static JCRNodeIteratorWrapper iterator(List<JCRNodeWrapper> nodes) {
        Iterator<JCRNodeWrapper> items = new ArrayList<>(nodes).iterator();
        return mock(JCRNodeIteratorWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
            case "iterator" -> items;
            case "hasNext" -> items.hasNext();
            case "next", "nextNode" -> items.next();
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
    }
}
