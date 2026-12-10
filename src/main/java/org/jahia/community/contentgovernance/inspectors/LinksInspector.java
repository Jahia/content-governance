package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.osgi.service.component.annotations.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component(service = Inspector.class)
public class LinksInspector implements ServerInspector {

    static final String RULE_NODE_TYPE = "contentgovernance:linksRule";
    static final String BROKEN = "broken";
    static final String HARDCODED_URLS = "hardcodedUrls";
    static final String MIXED_CONTENT = "mixedContent";
    static final String CHECK_EXTERNAL = "checkExternalLinks";
    static final int MAX_EXTERNAL = 50;
    // Set by jmix:externalLink and jmix:internalLink.
    static final String URL_PROPERTY = "j:url";
    static final String NODE_PROPERTY = "j:linknode";

    private static final IssueMessages MESSAGES = Common.messages(LinksInspector.class, "messages.links");
    private static final Pattern NOT_AN_ADDRESS = Pattern.compile("^(#|mailto:|tel:|javascript:|data:|sms:)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern JCR_PATH = Pattern.compile("(/sites/[^/?#]+(?:/[^?#]*)?)");

    enum Reach { FOUND, NOT_PUBLISHED, MISSING }

    /** What the links of a main resource lead to: the content of Jahia and the external addresses. */
    interface Resolver {
        /** The host names of the site of a node, in lower case. */
        Set<String> siteHosts(String nodeUuid);

        /** Whether the node at a JCR path, or with a uuid, exists and is published. */
        Reach internal(String pathOrUuid);

        /** The HTTP statuses of external addresses: 0 when unreachable, absent when not checked. */
        Map<String, Integer> external(Set<String> urls);
    }

    private record Link(Target target, String url, boolean anchor) {
    }

    private final TextFields fields;
    private final Resolver resolver;

    public LinksInspector() {
        this(TextFields.DEFINITIONS, new JcrLinkResolver());
    }

    LinksInspector(TextFields fields, Resolver resolver) {
        this.fields = fields;
        this.resolver = resolver;
    }

    @Override
    public String ruleNodeType() {
        return RULE_NODE_TYPE;
    }

    @Override
    public Scope scope() {
        return Scope.MAIN_RESOURCE;
    }

    @Override
    public List<String> checkIds() {
        return List.of(BROKEN, HARDCODED_URLS, MIXED_CONTENT);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public List<Issue> inspect(List<Rule> rules, List<Subject> subjects) {
        List<Link> links = new ArrayList<>();
        List<Link> references = new ArrayList<>();
        for (Subject subject : subjects) {
            collect(subject, links, references);
        }
        if (links.isEmpty() && references.isEmpty()) {
            return List.of();
        }
        String anyUuid = subjects.stream().map(Subject::nodeUuid).filter(Objects::nonNull).findFirst().orElse(null);
        Set<String> hosts = anyUuid == null ? Set.of() : resolver.siteHosts(anyUuid);
        boolean anyExternal = rules.stream()
                .anyMatch(rule -> rule.isEnabled(BROKEN) && !"false".equals(rule.property(CHECK_EXTERNAL)));
        Set<String> external = new LinkedHashSet<>();
        Map<String, Reach> internal = new HashMap<>();
        for (Link link : links) {
            String host = host(link.url());
            if (host != null && !hosts.contains(host) && link.anchor() && isWeb(link.url())
                    && external.size() < MAX_EXTERNAL) {
                external.add(link.url());
            }
        }
        Map<String, Integer> statuses = anyExternal && !external.isEmpty() ? resolver.external(external) : Map.of();
        List<Issue> issues = new ArrayList<>();
        for (Rule rule : rules) {
            boolean checkExternal = !"false".equals(rule.property(CHECK_EXTERNAL));
            for (Link link : links) {
                String host = host(link.url());
                if (rule.isEnabled(MIXED_CONTENT) && link.url().toLowerCase(Locale.ROOT).startsWith("http://")) {
                    issues.add(issue(rule, MIXED_CONTENT, link, Map.of()));
                }
                if (host != null && hosts.contains(host)) {
                    if (rule.isEnabled(HARDCODED_URLS) && link.anchor()) {
                        issues.add(issue(rule, HARDCODED_URLS, link, Map.of()));
                    }
                } else if (host != null) {
                    Integer status = checkExternal ? statuses.get(link.url()) : null;
                    if (rule.isEnabled(BROKEN) && status != null && isBroken(status)) {
                        issues.add(issue(rule, BROKEN, link, status == 0 ? Map.of(Common.PROBLEM, "unreachable")
                                : Map.of(Common.PROBLEM, "status", "status", String.valueOf(status))));
                    }
                } else if (rule.isEnabled(BROKEN)) {
                    Reach reach = link.url().contains("##ref:") ? Reach.MISSING : reachOf(jcrPath(link.url()), internal);
                    brokenIssue(rule, link, reach, issues);
                }
            }
            if (rule.isEnabled(BROKEN)) {
                for (Link reference : references) {
                    brokenIssue(rule, reference, reachOf(reference.url(), internal), issues);
                }
            }
        }
        return issues;
    }

    private Reach reachOf(String pathOrUuid, Map<String, Reach> internal) {
        return pathOrUuid == null ? Reach.FOUND : internal.computeIfAbsent(pathOrUuid, resolver::internal);
    }

    private static void brokenIssue(Rule rule, Link link, Reach reach, List<Issue> issues) {
        if (reach == Reach.MISSING) {
            issues.add(issue(rule, BROKEN, link, Map.of(Common.PROBLEM, "missing")));
        } else if (reach == Reach.NOT_PUBLISHED) {
            issues.add(issue(rule, BROKEN, link, Map.of(Common.PROBLEM, "notPublished")));
        }
    }

    private static Issue issue(Rule rule, String checkId, Link link, Map<String, String> more) {
        Map<String, String> data = new HashMap<>(more);
        data.put("url", Common.clip(link.url(), 500));
        return new Issue(rule.uuid(), checkId, link.target(), data);
    }

    private void collect(Subject subject, List<Link> links, List<Link> references) {
        for (String property : fields.richText(subject)) {
            Target target = Target.property(subject.nodeUuid(), property, subject.language());
            for (String value : subject.values(property)) {
                Html.Element html = Html.parse(value);
                for (Html.Element element : html.find("a", "img", "iframe", "source", "video", "audio", "embed",
                        "track", "object")) {
                    String url = element.attr(element.tag.equals("a") ? "href"
                            : element.tag.equals("object") ? "data" : "src");
                    if (url != null && !url.isBlank() && !NOT_AN_ADDRESS.matcher(url.strip()).find()) {
                        links.add(new Link(target, url.strip(), element.tag.equals("a")));
                    }
                }
            }
        }
        for (String url : subject.values(URL_PROPERTY)) {
            if (!url.isBlank() && !NOT_AN_ADDRESS.matcher(url.strip()).find()) {
                links.add(new Link(Target.property(subject.nodeUuid(), URL_PROPERTY, subject.language()), url.strip(),
                        true));
            }
        }
        for (String uuid : subject.values(NODE_PROPERTY)) {
            if (!uuid.isBlank()) {
                references.add(new Link(Target.property(subject.nodeUuid(), NODE_PROPERTY, subject.language()), uuid,
                        true));
            }
        }
    }

    static boolean isBroken(int status) {
        return status == 0 || status == 404 || status == 410 || status >= 500;
    }

    private static boolean isWeb(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    /** The host of an absolute address in lower case, or null for an address relative to the server. */
    static String host(String url) {
        if (url.startsWith("//") || isWeb(url)) {
            try {
                String host = new URI(url.replace(" ", "%20")).getHost();
                return host == null ? null : host.toLowerCase(Locale.ROOT);
            } catch (URISyntaxException e) {
                return null;
            }
        }
        return null;
    }

    /** The JCR path that an address of Jahia names, such as {@code /sites/digitall/home} for a page link. */
    static String jcrPath(String url) {
        String path = url;
        int end = indexOfAny(path, '?', '#');
        if (end >= 0) {
            path = path.substring(0, end);
        }
        Matcher matcher = JCR_PATH.matcher(URLDecoder.decode(path.replace("+", "%2B"), StandardCharsets.UTF_8));
        if (!matcher.find()) {
            return null;
        }
        String found = matcher.group(1);
        if (found.endsWith(".html") && !found.contains("/files/")) {
            found = found.substring(0, found.length() - ".html".length());
        }
        while (found.endsWith("/")) {
            found = found.substring(0, found.length() - 1);
        }
        return found;
    }

    private static int indexOfAny(String text, char a, char b) {
        int i = text.indexOf(a);
        int j = text.indexOf(b);
        return i < 0 ? j : j < 0 ? i : Math.min(i, j);
    }
}
