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
import java.util.List;
import java.util.Map;
import org.jahia.community.contentgovernance.api.BundleMessages;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class SitemapInspector implements ServerInspector {

    private static final IssueMessages MESSAGES = BundleMessages.of(
            SitemapInspector.class,
            "messages.sitemap",
            issue -> issue.checkId() + "." + issue.data().get("problem"));

    static final String RULE_NODE_TYPE = "contentgovernance:sitemapRule";
    static final String INVALID_SITEMAP = "invalidSitemap";
    // Set by the sitemap module: the root URL it publishes the sitemap under, context path included.
    static final String SITEMAP_ROOT_URL = "sitemapIndexURL";

    interface Fetcher {
        Fetched fetch(String url) throws IOException, InterruptedException;
    }

    record Fetched(int status, String body) {}

    private final Fetcher fetcher;

    public SitemapInspector() {
        this(SitemapInspector::get);
    }

    SitemapInspector(Fetcher fetcher) {
        this.fetcher = fetcher;
    }

    @Override
    public String ruleNodeType() {
        return RULE_NODE_TYPE;
    }

    @Override
    public Scope scope() {
        return Scope.SITE;
    }

    @Override
    public List<String> checkIds() {
        return List.of(INVALID_SITEMAP);
    }

    @Override
    public IssueMessages messages() {
        return MESSAGES;
    }

    @Override
    public List<Issue> inspect(List<Rule> rules, List<Subject> subjects) {
        List<Issue> issues = new ArrayList<>();
        for (Subject site : subjects) {
            String url = url(site.property(SITEMAP_ROOT_URL));
            Map<String, String> problem = url == null ? Map.of("problem", "noUrl") : problem(url);
            if (problem != null) {
                Map<String, String> data = new HashMap<>(problem);
                if (url != null) {
                    data.put("url", url);
                }
                for (Rule rule : rules) {
                    issues.add(new Issue(rule.uuid(), INVALID_SITEMAP, Target.node(site.nodeUuid()), data));
                }
            }
        }
        return issues;
    }

    static String url(String root) {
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

    private Map<String, String> problem(String url) {
        Fetched fetched;
        try {
            fetched = fetcher.fetch(url);
        } catch (IOException e) {
            return Map.of("problem", "unreachable");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Map.of("problem", "unreachable");
        }
        if (fetched.status() != 200) {
            return Map.of("problem", "status", "status", String.valueOf(fetched.status()));
        }
        String head = fetched.body().length() > 4096 ? fetched.body().substring(0, 4096) : fetched.body();
        if (!head.contains("<urlset") && !head.contains("<sitemapindex")) {
            return Map.of("problem", "notSitemap");
        }
        return null;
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
        return new Fetched(response.statusCode(), response.body());
    }
}
