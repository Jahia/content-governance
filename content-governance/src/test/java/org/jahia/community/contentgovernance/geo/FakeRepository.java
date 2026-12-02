package org.jahia.community.contentgovernance.geo;

import org.jahia.community.contentgovernance.geo.check.GuestVisibility;
import org.jahia.community.contentgovernance.geo.util.PublicUrls;
import org.jahia.community.contentgovernance.util.Locales;
import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeIteratorWrapper;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRPropertyWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRStoreProvider;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.JCRValueWrapper;
import org.jahia.services.content.JCRWorkspaceWrapper;
import org.jahia.services.content.QueryManagerWrapper;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.query.QueryResultAdapter;
import org.jahia.services.query.QueryResultWrapper;
import org.jahia.services.query.QueryResultWrapperImpl;
import org.jahia.services.query.QueryWrapper;
import org.mockito.MockedStatic;
import org.mockito.invocation.InvocationOnMock;

import javax.jcr.ItemNotFoundException;
import javax.jcr.PathNotFoundException;
import javax.jcr.PropertyIterator;
import javax.jcr.PropertyType;
import javax.jcr.ValueFormatException;
import javax.jcr.query.QueryResult;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * A repository in memory behind {@code JCRTemplate.getInstance()}, for the GEO classes that open their own
 * sessions. Two workspaces, {@code default} and {@code live}, each a tree of nodes with their properties, and a
 * guest view of {@code live} ({@link #withGuestSessions}) that hides what {@link #hideFromGuest} names, the way a
 * broken ACL inheritance hides a page from a crawler. Queries answer
 * {@code select * from [type] ... isdescendantnode(..., 'root')} (and {@code issamenode}) from the tree, which is
 * all the GEO checks ask.
 *
 * Every session that a class opens is recorded with its workspace and its locale ({@link #sessions}), so a test
 * can say that a {@code zh_CN} page was read in the {@code zh_CN} locale and not in the empty one.
 *
 * Close it (try-with-resources) to release the static mocks.
 */
public final class FakeRepository implements AutoCloseable {

    public static final String DEFAULT = "default";
    public static final String LIVE = "live";

    private static final Pattern FROM = Pattern.compile("from\\s+\\[([^\\]]+)\\]", Pattern.CASE_INSENSITIVE);
    private static final Pattern DESCENDANT = Pattern.compile("isdescendantnode\\(\\s*\\w+\\s*,\\s*'((?:[^']|'')*)'\\s*\\)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SAME = Pattern.compile("issamenode\\(\\s*\\w+\\s*,\\s*'((?:[^']|'')*)'\\s*\\)",
            Pattern.CASE_INSENSITIVE);

    private final Map<String, Map<String, Node>> workspaces = new HashMap<>();
    private final Set<String> hiddenFromGuest = new HashSet<>();
    private final List<String> sessions = new ArrayList<>();
    private final List<String> queries = new ArrayList<>();
    private final MockedStatic<JCRTemplate> jcr;
    private final List<MockedStatic<?>> statics = new ArrayList<>();
    private int saves;
    private int ids;

    public FakeRepository() {
        workspaces.put(DEFAULT, new LinkedHashMap<>());
        workspaces.put(LIVE, new LinkedHashMap<>());
        JCRTemplate template = mock(JCRTemplate.class, this::execute);
        jcr = mockStatic(JCRTemplate.class);
        jcr.when(JCRTemplate::getInstance).thenReturn(template);
    }

    @Override
    public void close() {
        for (int i = statics.size() - 1; i >= 0; i--) {
            statics.get(i).close();
        }
        jcr.close();
    }

    /**
     * Answers {@link GuestVisibility#inGuestSession} with a guest session of this repository, in the locale that
     * {@link Locales#of} gives for the language. The real one looks the guest user up through a class that cannot
     * load outside Jahia ({@code JCRUserNode}); every other method of GuestVisibility stays real.
     */
    public FakeRepository withGuestSessions() {
        MockedStatic<GuestVisibility> guest = kept(mockStatic(GuestVisibility.class, CALLS_REAL_METHODS));
        guest.when(() -> GuestVisibility.inGuestSession(any(), any())).thenAnswer(inv -> {
            Locale locale = Locales.of(inv.getArgument(0));
            sessions.add(LIVE + "/" + locale + "/guest");
            return inv.<GuestVisibility.GuestCallback<?>>getArgument(1).run(new View(LIVE, true, locale).session);
        });
        return this;
    }

    /**
     * Answers {@link PublicUrls#forNode(JCRNodeWrapper, String)} with the base and the render url of the node.
     * The real one reads the context path of {@code org.jahia.bin.Jahia}, whose class cannot initialise outside
     * Jahia.
     */
    public FakeRepository withPublicUrls() {
        MockedStatic<PublicUrls> urls = kept(mockStatic(PublicUrls.class, CALLS_REAL_METHODS));
        urls.when(() -> PublicUrls.forNode(any(JCRNodeWrapper.class), nullable(String.class)))
                .thenAnswer(inv -> address(inv.getArgument(0), inv.getArgument(1)));
        urls.when(() -> PublicUrls.forNode(any(JCRNodeWrapper.class), nullable(String.class), anyBoolean()))
                .thenAnswer(inv -> address(inv.getArgument(0), inv.getArgument(1)));
        return this;
    }

    /** A static mock that {@link #close()} closes, in the reverse order of the mocks. */
    private <T> MockedStatic<T> kept(MockedStatic<T> mock) {
        statics.add(mock);
        return mock;
    }

    private static String address(JCRNodeWrapper node, String base) {
        String url = node.getUrl();
        if (url == null) {
            throw new IllegalStateException("no url for " + node.getPath());
        }
        return (base == null ? "" : base.replaceAll("/+$", "")) + url;
    }

    // ---- building the tree ----

    /** A node of {@code workspace}, with every missing parent added as {@code nt:unstructured}. */
    public Node add(String workspace, String path, String type) {
        Map<String, Node> nodes = workspaces.get(workspace);
        String parent = parentOf(path);
        if (parent != null && !nodes.containsKey(parent)) {
            add(workspace, parent, "nt:unstructured");
        }
        Node n = new Node(workspace, path, type, "id-" + (++ids));
        nodes.put(path, n);
        return n;
    }

    /** A node of {@code live}. */
    public Node live(String path, String type) {
        return add(LIVE, path, type);
    }

    /** A node of {@code default}. */
    public Node edit(String path, String type) {
        return add(DEFAULT, path, type);
    }

    /** The node at {@code path} of {@code workspace}, or null. */
    public Node get(String workspace, String path) {
        return workspaces.get(workspace).get(path);
    }

    /** A site node in both workspaces, with its languages. */
    public Node site(String key, String... languages) {
        edit("/sites/" + key, "jnt:virtualsite").prop("j:languages", languages);
        return live("/sites/" + key, "jnt:virtualsite").prop("j:languages", languages);
    }

    /** Makes {@code path} and everything under it unreadable to guest. */
    public FakeRepository hideFromGuest(String path) {
        hiddenFromGuest.add(path);
        return this;
    }

    /** {@code workspace/locale}, with {@code /guest} for a guest session, for every session opened. */
    public List<String> sessions() {
        return sessions;
    }

    /** Every JCR-SQL2 statement run. */
    public List<String> queries() {
        return queries;
    }

    public int saves() {
        return saves;
    }

    /** A session of {@code workspace} as system, for a class that takes the session as an argument. */
    public JCRSessionWrapper session(String workspace, Locale locale) {
        return new View(workspace, false, locale).session;
    }

    // ---- the template ----

    private Object execute(InvocationOnMock invocation) throws Throwable {
        if (!invocation.getMethod().getName().startsWith("doExecute")) {
            return RETURNS_DEFAULTS.answer(invocation);
        }
        String workspace = DEFAULT;
        Locale locale = null;
        JCRCallback<?> callback = null;
        for (Object a : invocation.getArguments()) {
            if (LIVE.equals(a) || DEFAULT.equals(a)) {
                workspace = (String) a;
            } else if (a instanceof Locale) {
                locale = (Locale) a;
            } else if (a instanceof JCRCallback) {
                callback = (JCRCallback<?>) a;
            }
        }
        sessions.add(workspace + "/" + locale);
        return callback.doInJCR(new View(workspace, false, locale).session);
    }

    // ---- one node ----

    /** A node: its type, its properties and what a site node adds. */
    public final class Node {
        final String workspace;
        final String path;
        final String type;
        final String id;
        final Set<String> types = new LinkedHashSet<>();
        final Map<String, Object> props = new LinkedHashMap<>();
        String url;
        boolean noUrl;
        String serverName;
        List<String> aliases;
        String home;
        boolean aclBreak;

        Node(String workspace, String path, String type, String id) {
            this.workspace = workspace;
            this.path = path;
            this.type = type;
            this.id = id;
            types.add(type);
        }

        public Node prop(String name, Object value) {
            if (value == null) {
                props.remove(name);
            } else {
                props.put(name, value instanceof Integer ? Long.valueOf((Integer) value) : value);
            }
            return this;
        }

        public Object prop(String name) {
            return props.get(name);
        }

        public Node mixin(String... mixins) {
            types.addAll(Arrays.asList(mixins));
            return this;
        }

        /** What {@code getUrl()} answers; {@code <path>.html} when not set. */
        /** No address at all: getUrl() answers null, and PublicUrls (withPublicUrls) fails for the node. */
        public Node noUrl() {
            this.noUrl = true;
            return this;
        }

        public Node url(String url) {
            this.url = url;
            return this;
        }

        /** For a site node: its server name and its aliases. */
        public Node serverName(String name, String... aliases) {
            this.serverName = name;
            this.aliases = Arrays.asList(aliases);
            return this;
        }

        /** For a site node: the path of its home page. */
        public Node home(String path) {
            this.home = path;
            return this;
        }

        /** Whether the node breaks the inheritance of its ACL, which is how PrivateStore keeps it to the module. */
        public boolean isPrivate() {
            return aclBreak;
        }

        public Node makePrivate() {
            this.aclBreak = true;
            return this;
        }

        public String id() {
            return id;
        }

        public String path() {
            return path;
        }

        public boolean is(String t) {
            return types.contains(t);
        }

        String name() {
            return path.substring(path.lastIndexOf('/') + 1);
        }
    }

    /** A reference property value: the identifier of the node it points at. */
    public static final class Ref {
        final String id;
        final boolean weak;

        public Ref(String id, boolean weak) {
            this.id = id;
            this.weak = weak;
        }
    }

    // ---- one session ----

    private final class View {
        final String workspace;
        final boolean guest;
        final Locale locale;
        final JCRSessionWrapper session;
        final Map<Node, JCRNodeWrapper> mocks = new HashMap<>();

        View(String workspace, boolean guest, Locale locale) {
            this.workspace = workspace;
            this.guest = guest;
            this.locale = locale;
            this.session = mock(JCRSessionWrapper.class, this::sessionAnswer);
        }

        Map<String, Node> nodes() {
            return workspaces.get(workspace);
        }

        boolean visible(Node n) {
            if (n == null) {
                return false;
            }
            if (!guest) {
                return true;
            }
            for (String hidden : hiddenFromGuest) {
                if (n.path.equals(hidden) || n.path.startsWith(hidden + "/")) {
                    return false;
                }
            }
            return true;
        }

        Node find(String path) {
            Node n = nodes().get(path);
            return visible(n) ? n : null;
        }

        JCRNodeWrapper node(String path) throws PathNotFoundException {
            Node n = find(path);
            if (n == null) {
                throw new PathNotFoundException(path);
            }
            return wrap(n);
        }

        JCRNodeWrapper wrap(Node n) {
            return mocks.computeIfAbsent(n, k -> {
                Class<? extends JCRNodeWrapper> type = k.is("jnt:virtualsite") ? JCRSiteNode.class : JCRNodeWrapper.class;
                return mock(type, (org.mockito.stubbing.Answer<Object>) inv -> nodeAnswer(k, inv));
            });
        }

        List<Node> children(Node parent) {
            List<Node> out = new ArrayList<>();
            for (Node n : nodes().values()) {
                if (parent.path.equals(parentOf(n.path)) && visible(n)) {
                    out.add(n);
                }
            }
            return out;
        }

        String resolve(Node from, String rel) {
            return rel.startsWith("/") ? rel : (from.path.equals("/") ? "" : from.path) + "/" + rel;
        }

        Object sessionAnswer(InvocationOnMock inv) throws Throwable {
            Object[] a = inv.getArguments();
            switch (inv.getMethod().getName()) {
                case "getNode":
                    return node((String) a[0]);
                case "nodeExists":
                case "itemExists":
                    return find((String) a[0]) != null;
                case "getNodeByIdentifier":
                    for (Node n : nodes().values()) {
                        if (n.id.equals(a[0]) && visible(n)) {
                            return wrap(n);
                        }
                    }
                    throw new ItemNotFoundException((String) a[0]);
                case "getLocale":
                    return locale;
                case "save":
                    saves++;
                    return null;
                case "getWorkspace":
                    return workspace();
                default:
                    return RETURNS_DEFAULTS.answer(inv);
            }
        }

        JCRWorkspaceWrapper workspace() {
            QueryManagerWrapper qm = mock(QueryManagerWrapper.class, inv -> "createQuery".equals(inv.getMethod().getName())
                    ? query((String) inv.getArgument(0)) : RETURNS_DEFAULTS.answer(inv));
            JCRWorkspaceWrapper ws = mock(JCRWorkspaceWrapper.class);
            when(ws.getQueryManager()).thenReturn(qm);
            when(ws.getName()).thenReturn(workspace);
            return ws;
        }

        QueryWrapper query(String sql) {
            queries.add(sql);
            long[] limit = {Long.MAX_VALUE};
            return mock(QueryWrapper.class, inv -> {
                switch (inv.getMethod().getName()) {
                    case "setLimit":
                        limit[0] = inv.getArgument(0);
                        return null;
                    case "execute":
                        List<Node> found = run(sql);
                        List<Node> limited = found.subList(0, (int) Math.min(found.size(), limit[0]));
                        return result(limited);
                    default:
                        return RETURNS_DEFAULTS.answer(inv);
                }
            });
        }

        /**
         * Jahia's own wrapper around a javax.jcr result, as LegacyLayoutTest builds it: QueryResultWrapper names
         * solr classes that are not on the unit-test classpath, so it cannot be mocked.
         */
        QueryResultWrapper result(List<Node> nodes) {
            QueryResult found = mock(QueryResult.class, r -> {
                switch (r.getMethod().getName()) {
                    case "getSelectorNames":
                        return new String[0];
                    case "getNodes":
                        return iterator(nodes);
                    default:
                        return RETURNS_DEFAULTS.answer(r);
                }
            });
            JCRStoreProvider provider = mock(JCRStoreProvider.class, r -> "getNodeWrapper".equals(r.getMethod().getName())
                    ? r.getArgument(0) : RETURNS_DEFAULTS.answer(r));
            return QueryResultWrapperImpl.wrap(List.of(new QueryResultAdapter(found, provider, session)), Long.MAX_VALUE);
        }

        List<Node> run(String sql) {
            List<Node> out = new ArrayList<>();
            Matcher from = FROM.matcher(sql);
            String type = from.find() ? from.group(1) : null;
            Matcher d = DESCENDANT.matcher(sql);
            String root = d.find() ? d.group(1).replace("''", "'") : null;
            Matcher s = SAME.matcher(sql);
            String same = s.find() ? s.group(1).replace("''", "'") : null;
            for (Node n : nodes().values()) {
                if (!visible(n) || (type != null && !n.is(type))) {
                    continue;
                }
                boolean under = root == null || n.path.startsWith(root + "/");
                if (under || n.path.equals(same)) {
                    out.add(n);
                }
            }
            return out;
        }

        JCRNodeIteratorWrapper iterator(List<Node> nodes) {
            Iterator<Node> it = new ArrayList<>(nodes).iterator();
            List<JCRNodeWrapper> wrapped = new ArrayList<>();
            for (Node n : nodes) {
                wrapped.add(wrap(n));
            }
            Iterator<JCRNodeWrapper> forEach = wrapped.iterator();
            return mock(JCRNodeIteratorWrapper.class, inv -> {
                switch (inv.getMethod().getName()) {
                    case "hasNext":
                        return it.hasNext();
                    case "next":
                    case "nextNode":
                        return wrap(it.next());
                    case "iterator":
                        return forEach;
                    case "getSize":
                        return (long) nodes.size();
                    default:
                        return RETURNS_DEFAULTS.answer(inv);
                }
            });
        }

        Object nodeAnswer(Node n, InvocationOnMock inv) throws Throwable {
            Object[] a = inv.getArguments();
            switch (inv.getMethod().getName()) {
                case "getPath":
                    return n.path;
                case "getName":
                    return n.name();
                case "getIdentifier":
                    return n.id;
                case "getPrimaryNodeTypeName":
                    return n.type;
                case "isNodeType":
                    return n.is((String) a[0]);
                case "hasProperty":
                    return n.props.containsKey((String) a[0]);
                case "getProperty":
                    if (!n.props.containsKey((String) a[0])) {
                        throw new PathNotFoundException((String) a[0]);
                    }
                    return property(n, (String) a[0]);
                case "getProperties":
                    return properties(n);
                case "getWeakReferences":
                    return weakReferences(n);
                case "setProperty":
                    n.prop((String) a[0], a[1]);
                    return a[1] == null ? null : property(n, (String) a[0]);
                case "hasNode":
                    return find(resolve(n, (String) a[0])) != null;
                case "getNode":
                    return node(resolve(n, (String) a[0]));
                case "getNodes":
                    return iterator(matching(children(n), a.length == 0 ? null : a[0]));
                case "addNode":
                    return wrap(add(workspace, resolve(n, (String) a[0]), a.length > 1 ? (String) a[1] : "nt:unstructured"));
                case "addMixin":
                    n.mixin((String) a[0]);
                    return null;
                case "remove":
                    nodes().keySet().removeIf(p -> p.equals(n.path) || p.startsWith(n.path + "/"));
                    return null;
                case "getParent":
                    String parent = parentOf(n.path);
                    if (parent == null) {
                        throw new ItemNotFoundException(n.path);
                    }
                    return node(parent);
                case "getSession":
                    return session;
                case "getUrl":
                    return n.noUrl ? null : n.url != null ? n.url : n.path + ".html";
                case "getResolveSite":
                    for (String p = n.path; p != null; p = parentOf(p)) {
                        Node s = find(p);
                        if (s != null && s.is("jnt:virtualsite")) {
                            return wrap(s);
                        }
                    }
                    return null;
                case "getAclInheritanceBreak":
                    return n.aclBreak;
                case "setAclInheritanceBreak":
                    n.aclBreak = (Boolean) a[0];
                    return true;
                case "getDisplayableName":
                    return n.props.containsKey("jcr:title") ? String.valueOf(n.props.get("jcr:title")) : n.name();
                case "getHome":
                    return n.home == null ? null : node(n.home);
                case "getServerName":
                    return n.serverName;
                case "getServerNameAliases":
                    return n.aliases;
                case "getSiteKey":
                    return n.name();
                case "getLanguages":
                    Object langs = n.props.get("j:languages");
                    return langs == null ? new LinkedHashSet<>() : new LinkedHashSet<>(Arrays.asList((String[]) langs));
                case "toString":
                    return "FakeNode(" + n.path + ")";
                case "hashCode":
                    return System.identityHashCode(inv.getMock());
                case "equals":
                    return inv.getMock() == a[0];
                default:
                    return RETURNS_DEFAULTS.answer(inv);
            }
        }

        List<Node> matching(List<Node> nodes, Object pattern) {
            if (!(pattern instanceof String)) {
                return nodes;
            }
            List<Pattern> globs = new ArrayList<>();
            for (String glob : ((String) pattern).split("\\|")) {
                globs.add(Pattern.compile(Pattern.quote(glob.trim()).replace("*", "\\E.*\\Q")));
            }
            List<Node> out = new ArrayList<>();
            for (Node n : nodes) {
                if (globs.stream().anyMatch(g -> g.matcher(n.name()).matches())) {
                    out.add(n);
                }
            }
            return out;
        }

        /** Every weak reference property of the workspace, single or multiple, that names {@code target}. */
        PropertyIterator weakReferences(Node target) {
            List<JCRPropertyWrapper> found = new ArrayList<>();
            for (Node n : nodes().values()) {
                for (Map.Entry<String, Object> p : n.props.entrySet()) {
                    Object[] values = p.getValue() instanceof Object[] ? (Object[]) p.getValue() : new Object[]{p.getValue()};
                    for (Object v : values) {
                        if (v instanceof Ref && ((Ref) v).weak && ((Ref) v).id.equals(target.id)) {
                            JCRPropertyWrapper prop = property(n, p.getKey());
                            String path = n.path + "/" + p.getKey();
                            found.add(mock(JCRPropertyWrapper.class, inv -> "getPath".equals(inv.getMethod().getName())
                                    ? path : inv.getMethod().invoke(prop, inv.getArguments())));
                            break;
                        }
                    }
                }
            }
            Iterator<JCRPropertyWrapper> it = found.iterator();
            return mock(PropertyIterator.class, inv -> {
                switch (inv.getMethod().getName()) {
                    case "hasNext":
                        return it.hasNext();
                    case "next":
                    case "nextProperty":
                        return it.next();
                    default:
                        return RETURNS_DEFAULTS.answer(inv);
                }
            });
        }

        PropertyIterator properties(Node n) {
            Iterator<String> names = new ArrayList<>(n.props.keySet()).iterator();
            return mock(PropertyIterator.class, inv -> {
                switch (inv.getMethod().getName()) {
                    case "hasNext":
                        return names.hasNext();
                    case "next":
                    case "nextProperty":
                        return property(n, names.next());
                    default:
                        return RETURNS_DEFAULTS.answer(inv);
                }
            });
        }

        JCRPropertyWrapper property(Node n, String name) {
            Object value = n.props.get(name);
            return mock(JCRPropertyWrapper.class, inv -> {
                switch (inv.getMethod().getName()) {
                    case "getName":
                        return name;
                    case "isMultiple":
                        return value instanceof Object[];
                    case "getType":
                        return typeOf(value instanceof Object[] && ((Object[]) value).length > 0 ? ((Object[]) value)[0] : value);
                    case "getValues":
                        if (!(value instanceof Object[])) {
                            throw new ValueFormatException(name + " is single");
                        }
                        Object[] values = (Object[]) value;
                        JCRValueWrapper[] out = new JCRValueWrapper[values.length];
                        for (int i = 0; i < values.length; i++) {
                            out[i] = value(values[i]);
                        }
                        return out;
                    case "getValue":
                        if (value instanceof Object[]) {
                            throw new ValueFormatException(name + " is multiple");
                        }
                        return value(value);
                    case "getNode":
                        return session.getNodeByIdentifier(((Ref) value).id);
                    case "toString":
                        return name + "=" + value;
                    default:
                        if (value instanceof Object[]) {
                            throw new ValueFormatException(name + " is multiple");
                        }
                        return read(value, inv);
                }
            });
        }

        JCRValueWrapper value(Object v) {
            return mock(JCRValueWrapper.class, inv -> "getType".equals(inv.getMethod().getName()) ? typeOf(v) : read(v, inv));
        }
    }

    // ---- values ----

    private static Object read(Object value, InvocationOnMock inv) throws Throwable {
        switch (inv.getMethod().getName()) {
            case "getString":
                if (value instanceof Calendar) {
                    return ((Calendar) value).toInstant().toString();
                }
                return value instanceof Ref ? ((Ref) value).id : String.valueOf(value);
            case "getBoolean":
                return value instanceof Boolean ? value : Boolean.parseBoolean(String.valueOf(value));
            case "getLong":
                return value instanceof Number ? ((Number) value).longValue() : Long.parseLong(String.valueOf(value));
            case "getDouble":
                return value instanceof Number ? ((Number) value).doubleValue() : Double.parseDouble(String.valueOf(value));
            case "getDate":
                if (!(value instanceof Calendar)) {
                    throw new ValueFormatException("not a date: " + value);
                }
                return value;
            default:
                return RETURNS_DEFAULTS.answer(inv);
        }
    }

    private static int typeOf(Object v) {
        if (v instanceof Boolean) {
            return PropertyType.BOOLEAN;
        }
        if (v instanceof Long || v instanceof Integer) {
            return PropertyType.LONG;
        }
        if (v instanceof Double) {
            return PropertyType.DOUBLE;
        }
        if (v instanceof Calendar) {
            return PropertyType.DATE;
        }
        if (v instanceof Ref) {
            return ((Ref) v).weak ? PropertyType.WEAKREFERENCE : PropertyType.REFERENCE;
        }
        return PropertyType.STRING;
    }

    /** {@code days} days ago, as a repository date. */
    public static Calendar daysAgo(int days) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -days);
        return c;
    }

    private static String parentOf(String path) {
        if (path == null || path.equals("/")) {
            return null;
        }
        int i = path.lastIndexOf('/');
        return i <= 0 ? "/" : path.substring(0, i);
    }
}
