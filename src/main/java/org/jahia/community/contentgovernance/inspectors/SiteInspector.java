package org.jahia.community.contentgovernance.inspectors;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class SiteInspector implements ServerInspector {

    static final String GROUP_NODE_TYPE = "contentgovernance:site";
    static final String INVALID_SITEMAP = "invalidSitemap";
    static final String ROBOTS_PRESENT = "robotsPresent";
    static final String NAMED_IN_ROBOTS = "namedInRobots";
    static final String LLMS_PRESENT = "llmsPresent";
    // Set by the sitemap module: the root URL it publishes the sitemap under, context path included.
    static final String SITEMAP_ROOT_URL = "sitemapIndexURL";
    static final List<String> AI_CRAWLERS = List.of(
            "gptbot",
            "chatgpt-user",
            "oai-searchbot",
            "claudebot",
            "claude-searchbot",
            "claude-user",
            "anthropic-ai",
            "perplexitybot",
            "google-extended",
            "ccbot",
            "applebot-extended",
            "bytespider",
            "meta-externalagent",
            "amazonbot",
            "mistralai-user");
    private static final int MAX_BODY = 512 * 1024;

    private static final IssueMessages MESSAGES = Common.messages(SiteInspector.class, "messages.site");

    interface Fetcher {
        Fetched fetch(String url) throws IOException, InterruptedException;
    }

    record Fetched(int status, String body) {}

    private final Fetcher fetcher;

    public SiteInspector() {
        this(SiteInspector::get);
    }

    SiteInspector(Fetcher fetcher) {
        this.fetcher = fetcher;
    }

    @Override
    public Set<String> groupNodeTypes() {
        return Set.of(GROUP_NODE_TYPE);
    }

    @Override
    public Scope scope() {
        return Scope.SITE;
    }

    @Override
    public List<String> checkIds() {
        return List.of(INVALID_SITEMAP, ROBOTS_PRESENT, NAMED_IN_ROBOTS, LLMS_PRESENT);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
        boolean sitemap = groups.stream().anyMatch(r -> r.isEnabled(INVALID_SITEMAP));
        boolean robots = groups.stream().anyMatch(r -> r.isEnabled(ROBOTS_PRESENT) || r.isEnabled(NAMED_IN_ROBOTS));
        boolean llms = groups.stream().anyMatch(r -> r.isEnabled(LLMS_PRESENT));
        List<Issue> issues = new ArrayList<>();
        for (Subject site : subjects) {
            String root = site.property(SITEMAP_ROOT_URL);
            Map<String, Map<String, String>> found = new LinkedHashMap<>();
            if (sitemap) {
                String url = sitemapUrl(root);
                Map<String, String> problem = url == null ? Map.of(Common.PROBLEM, "noUrl") : sitemapProblem(url);
                if (problem != null) {
                    Map<String, String> data = new HashMap<>(problem);
                    if (url != null) {
                        data.put("url", url);
                    }
                    found.put(INVALID_SITEMAP, data);
                }
            }
            String origin = origin(root);
            if (origin == null) {
                found.put(ROBOTS_PRESENT, Map.of(Common.PROBLEM, "noUrl"));
                found.put(LLMS_PRESENT, Map.of(Common.PROBLEM, "noUrl"));
            } else {
                if (robots) {
                    String url = origin + "/robots.txt";
                    Fetched fetched = fetch(url);
                    if (fetched.status() != 200) {
                        found.put(ROBOTS_PRESENT, missing(url, fetched));
                    } else if (!namesAiCrawler(fetched.body())) {
                        found.put(NAMED_IN_ROBOTS, Map.of("url", url));
                    }
                }
                if (llms) {
                    String url = origin + "/llms.txt";
                    Fetched fetched = fetch(url);
                    if (fetched.status() != 200) {
                        found.put(LLMS_PRESENT, missing(url, fetched));
                    }
                }
            }
            for (CheckGroup group : groups) {
                found.forEach((checkId, data) -> {
                    if (group.isEnabled(checkId)) {
                        issues.add(new Issue(group.uuid(), checkId, Target.node(site.nodeUuid()), data));
                    }
                });
            }
        }
        return issues;
    }

    static String sitemapUrl(String root) {
        if (root == null || root.isBlank()) {
            return null;
        }
        URI uri;
        try {
            uri = new URI(root.strip());
        } catch (URISyntaxException e) {
            return null;
        }
        if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null) {
            return null;
        }
        String base = uri.toString();
        return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + "/sitemap.xml";
    }

    private Map<String, String> sitemapProblem(String url) {
        Fetched fetched = fetch(url);
        if (fetched.status() == 0) {
            return Map.of(Common.PROBLEM, "unreachable");
        }
        if (fetched.status() != 200) {
            return Map.of(Common.PROBLEM, "status", "status", String.valueOf(fetched.status()));
        }
        String head = fetched.body().length() > 4096 ? fetched.body().substring(0, 4096) : fetched.body();
        if (!head.contains("<urlset") && !head.contains("<sitemapindex")) {
            return Map.of(Common.PROBLEM, "notSitemap");
        }
        return null;
    }

    private static Map<String, String> missing(String url, Fetched fetched) {
        return fetched.status() == 0
                ? Map.of(Common.PROBLEM, "unreachable", "url", url)
                : Map.of(Common.PROBLEM, "status", "url", url, "status", String.valueOf(fetched.status()));
    }

    private Fetched fetch(String url) {
        try {
            return fetcher.fetch(url);
        } catch (IOException e) {
            return new Fetched(0, "");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Fetched(0, "");
        }
    }

    static boolean namesAiCrawler(String robots) {
        for (String line : robots.split("\\R")) {
            String group = line.strip().toLowerCase(Locale.ROOT);
            if (group.startsWith("user-agent:")) {
                String agent = group.substring("user-agent:".length()).strip();
                if (AI_CRAWLERS.stream().anyMatch(agent::startsWith)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The scheme, host and port of the root URL of the site, where crawlers look for robots.txt and llms.txt. */
    static String origin(String root) {
        if (root == null || root.isBlank()) {
            return null;
        }
        URI uri;
        try {
            uri = new URI(root.strip());
        } catch (URISyntaxException e) {
            return null;
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https") || uri.getHost() == null) {
            return null;
        }
        return scheme + "://" + uri.getHost() + (uri.getPort() < 0 ? "" : ":" + uri.getPort());
    }

    private static Fetched get(String url) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        String body = response.body();
        return new Fetched(response.statusCode(), body.length() > MAX_BODY ? body.substring(0, MAX_BODY) : body);
    }
}
