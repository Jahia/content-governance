package org.jahia.community.contentgovernance.inspectors;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.util.Timeout;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.jahia.services.notification.HttpClientService;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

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
        Fetched fetch(String url) throws IOException;
    }

    record Fetched(int status, String body) {}

    private Fetcher fetcher;

    public SiteInspector() {}

    SiteInspector(Fetcher fetcher) {
        this.fetcher = fetcher;
    }

    @Reference
    void setHttpClientService(HttpClientService http) {
        fetcher = url -> get(http, url);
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
            URI origin = origin(root);
            if (origin == null) {
                found.put(ROBOTS_PRESENT, Map.of(Common.PROBLEM, "noUrl"));
                found.put(LLMS_PRESENT, Map.of(Common.PROBLEM, "noUrl"));
            } else {
                if (robots) {
                    String url = origin.resolve("/robots.txt").toString();
                    Fetched fetched = fetch(url);
                    if (fetched.status() != 200) {
                        found.put(ROBOTS_PRESENT, missing(url, fetched));
                    } else if (!namesAiCrawler(fetched.body())) {
                        found.put(NAMED_IN_ROBOTS, Map.of("url", url));
                    }
                }
                if (llms) {
                    String url = origin.resolve("/llms.txt").toString();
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
        URI web = webRoot(root);
        if (web == null) {
            return null;
        }
        // URI.resolve drops the last segment of a path that does not end with a slash.
        URI folder = web.getPath().endsWith("/") ? web : URI.create(web + "/");
        return folder.resolve("sitemap.xml").toString();
    }

    private static URI webRoot(String root) {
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
        return uri;
    }

    private Map<String, String> sitemapProblem(String url) {
        Fetched fetched = fetch(url);
        if (fetched.status() == 0) {
            return Map.of(Common.PROBLEM, "unreachable");
        }
        if (fetched.status() != 200) {
            return Map.of(Common.PROBLEM, "status", "status", String.valueOf(fetched.status()));
        }
        Element root = Jsoup.parse(fetched.body(), "", Parser.xmlParser()).firstElementChild();
        String name = root == null ? "" : root.tag().localName();
        if (!name.equals("urlset") && !name.equals("sitemapindex")) {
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

    /** The root of the host of the site, where crawlers look for robots.txt and llms.txt. */
    static URI origin(String root) {
        URI web = webRoot(root);
        return web == null ? null : web.resolve("/");
    }

    private static Fetched get(HttpClientService http, String url) throws IOException {
        CloseableHttpClient client = http.getHttpClient(url);
        HttpGet request = new HttpGet(url);
        request.setConfig(http.getRequestConfigBuilder(client)
                .setConnectTimeout(Timeout.ofSeconds(5))
                .setResponseTimeout(Timeout.ofSeconds(10))
                .build());
        try (CloseableHttpResponse response = client.execute(request)) {
            HttpEntity entity = response.getEntity();
            String body = entity == null ? "" : EntityUtils.toString(entity, StandardCharsets.UTF_8, MAX_BODY);
            return new Fetched(response.getCode(), body);
        } catch (ParseException e) {
            throw new IOException(e);
        }
    }
}
