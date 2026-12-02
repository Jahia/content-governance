package org.jahia.community.contentgovernance.rules;

import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRPropertyWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import javax.jcr.RepositoryException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.mock;

/** The order that the defaults of the system site give to the child nodes of the tree, and the moves and switches. */
class TreeLayoutTest {

    private Fake tree;
    private JCRSessionWrapper session;
    private final List<String> moves = new ArrayList<>();

    @BeforeEach
    void buildTheTree() {
        session = mock(JCRSessionWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
            case "nodeExists" -> tree != null && ContentDomains.TREE.equals(invocation.getArgument(0));
            case "getNode" -> tree.node;
            case "move" -> {
                move(invocation.getArgument(0), invocation.getArgument(1));
                yield null;
            }
            default -> RETURNS_DEFAULTS.answer(invocation);
        });
        tree = new Fake(null, ContentDomains.TREE.substring(ContentDomains.TREE.lastIndexOf('/') + 1), "jnt:contentFolder");
    }

    private Fake domain(String id) {
        return tree.add(id, ContentDomains.DOMAIN_TYPE).with("domainId", id);
    }

    private static Fake subdomain(Fake domain, String id) {
        return domain.add(id, ContentDomains.SUBDOMAIN_TYPE).with("subdomainId", id);
    }

    private static Fake rule(Fake subdomain, String name, String id) {
        return subdomain.add(name, ContentRules.TYPE).with(RuleValues.RULE_ID, id);
    }

    private void move(String from, String to) {
        moves.add(from + " > " + to);
        Fake node = tree.find(from);
        Fake parent = tree.find(to.substring(0, to.lastIndexOf('/')));
        node.parent.children.remove(node);
        node.parent = parent;
        parent.children.add(node);
    }

    @Test
    @DisplayName("the named child nodes come first, in the order of the layout, then the others in their order")
    void ordered_putsTheNamedNodesFirst() {
        assertThat(TreeLayout.ordered(List.of("health", "links", "vitals", "seo"), List.of("seo", "health")))
                .containsExactly("seo", "health", "links", "vitals");
    }

    @Test
    @DisplayName("a name that is not a child node, or that comes twice, is left out")
    void ordered_leavesOutWhatIsNotAChild() {
        assertThat(TreeLayout.ordered(List.of("health", "links"), List.of("links", "seo", "links")))
                .containsExactly("links", "health");
        assertThat(TreeLayout.ordered(List.of("health", "links"), List.of())).containsExactly("health", "links");
    }

    @Test
    @DisplayName("the layout moves, orders and switches the nodes of the tree, and counts each change")
    void write_movesOrdersAndSwitchesTheTree() throws RepositoryException {
        Fake quality = domain("quality").with(RuleValues.ENABLED, false);
        Fake accessibility = subdomain(quality, "accessibility");
        rule(accessibility, "image-alt", "html.imageAltMissing");
        Fake seo = subdomain(quality, "seo");
        rule(seo, "title", "seo.title");
        Fake geo = domain("geo");
        Fake score = subdomain(geo, "geo.score");
        rule(score, "meta-description", "seo.metaDescription");
        tree.add("j:acl", "jnt:acl");

        int changed = TreeLayout.write(session, SiteLayout.parse("""
                {"domains": [{"id": "geo", "subdomains": [{"id": "seo", "rules": ["seo.metaDescription", "seo.title"]},
                                                          {"id": "geo.score", "rules": []}]},
                             {"id": "quality", "subdomains": [{"id": "accessibility", "rules": ["html.imageAltMissing"]}]},
                             {"id": "unknown", "subdomains": [{"id": "nowhere", "rules": ["no.rule"]}]}],
                 "off": ["geo.score", "html.imageAltMissing"]}
                """));

        String root = ContentDomains.TREE;
        // A subdomain moves under the domain that holds it in the layout, then a rule under its subdomain
        assertThat(moves).containsExactly(root + "/quality/seo > " + root + "/geo/seo",
                root + "/geo/geo.score/meta-description > " + root + "/geo/seo/meta-description");
        assertThat(tree.childNames()).containsExactly("j:acl", "geo", "quality");
        assertThat(geo.childNames()).containsExactly("seo", "geo.score");
        assertThat(seo.childNames()).containsExactly("meta-description", "title");
        // Off when the layout switches it off, on when it places it; a node with no switch is on
        assertThat(score.enabled()).isFalse();
        assertThat(accessibility.child("image-alt").enabled()).isFalse();
        assertThat(quality.enabled()).isTrue();
        assertThat(geo.properties).doesNotContainKey(RuleValues.ENABLED);
        // 2 moves, 3 new orders (the domains, the subdomains of geo, the rules of seo) and 3 switches
        assertThat(changed).isEqualTo(8);
    }

    @Test
    @DisplayName("a layout that the tree already follows changes nothing")
    void write_sameLayout_changesNothing() throws RepositoryException {
        Fake geo = domain("geo");
        rule(subdomain(geo, "seo"), "title", "seo.title");

        int changed = TreeLayout.write(session, SiteLayout.parse("""
                {"domains": [{"id": "geo", "subdomains": [{"id": "seo", "rules": ["seo.title"]}]}], "off": []}
                """));

        assertThat(changed).isZero();
        assertThat(moves).isEmpty();
    }

    @Test
    @DisplayName("a node stays where it is when the domain that the layout names already has a node of its name")
    void write_nameTaken_staysInPlace() throws RepositoryException {
        Fake quality = domain("quality");
        subdomain(quality, "seo");
        Fake geo = domain("geo");
        geo.add("seo", ContentDomains.SUBDOMAIN_TYPE).with("subdomainId", "geo.seo");

        TreeLayout.write(session, SiteLayout.parse("""
                {"domains": [{"id": "geo", "subdomains": [{"id": "seo", "rules": []}]}], "off": []}
                """));

        assertThat(moves).isEmpty();
        assertThat(quality.childNames()).containsExactly("seo");
    }

    @Test
    @DisplayName("with no tree in the system site, nothing is written")
    void write_noTree_writesNothing() throws RepositoryException {
        tree = null;

        assertThat(TreeLayout.write(session, SiteLayout.NONE)).isZero();
    }

    /** A node of the tree in memory: its types, its properties, its child nodes in their order. */
    private final class Fake implements Answer<Object> {

        private Fake parent;
        private final String name;
        private final Set<String> types;
        final Map<String, Object> properties = new HashMap<>();
        final List<Fake> children = new ArrayList<>();
        final JCRNodeWrapper node;

        Fake(Fake parent, String name, String... types) {
            this.parent = parent;
            this.name = name;
            this.types = Set.of(types);
            node = mock(JCRNodeWrapper.class, this);
        }

        Fake add(String childName, String... childTypes) {
            Fake child = new Fake(this, childName, childTypes);
            children.add(child);
            return child;
        }

        Fake with(String property, Object value) {
            properties.put(property, value);
            return this;
        }

        Fake child(String childName) {
            return children.stream().filter(child -> child.name.equals(childName)).findFirst().orElse(null);
        }

        List<String> childNames() {
            return children.stream().map(child -> child.name).toList();
        }

        boolean enabled() {
            return !Boolean.FALSE.equals(properties.get(RuleValues.ENABLED));
        }

        String path() {
            return parent == null ? ContentDomains.TREE : parent.path() + "/" + name;
        }

        Fake find(String path) {
            if (path.equals(path())) {
                return this;
            }
            for (Fake child : children) {
                Fake found = child.find(path);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }

        @Override
        public Object answer(InvocationOnMock invocation) throws Throwable {
            Object[] args = invocation.getArguments();
            return switch (invocation.getMethod().getName()) {
                case "getName" -> name;
                case "getPath", "toString" -> path();
                case "getParent" -> parent == null ? null : parent.node;
                case "getSession" -> session;
                case "isNodeType" -> types.contains((String) args[0]);
                case "getNodes" -> iterator(children.stream().map(child -> child.node).toList());
                case "hasNode" -> child((String) args[0]) != null;
                case "hasProperty" -> properties.containsKey((String) args[0]);
                case "getProperty" -> property(properties.get((String) args[0]));
                case "setProperty" -> {
                    properties.put((String) args[0], args[1]);
                    yield null;
                }
                case "orderBefore" -> {
                    Fake moved = child((String) args[0]);
                    children.remove(moved);
                    children.add(moved);
                    yield null;
                }
                default -> RETURNS_DEFAULTS.answer(invocation);
            };
        }

        private static JCRPropertyWrapper property(Object value) {
            return mock(JCRPropertyWrapper.class, invocation -> switch (invocation.getMethod().getName()) {
                case "getString" -> String.valueOf(value);
                case "getBoolean" -> value;
                default -> RETURNS_DEFAULTS.answer(invocation);
            });
        }
    }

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
