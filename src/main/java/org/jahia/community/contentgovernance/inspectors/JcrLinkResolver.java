package org.jahia.community.contentgovernance.inspectors;

import java.io.IOException;
import java.net.URI;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import javax.jcr.ItemNotFoundException;
import javax.jcr.RepositoryException;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.util.Timeout;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.notification.HttpClientService;
import org.jahia.services.notification.SsrfProtectionDnsResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class JcrLinkResolver implements LinksInspector.Resolver {

    private static final Logger logger = LoggerFactory.getLogger(JcrLinkResolver.class);
    private static final String EDIT = "default";
    private static final String LIVE = "live";
    private static final Timeout TIMEOUT = Timeout.ofSeconds(5);
    private static final int PARALLEL = 4;
    private final HttpClientService http;

    JcrLinkResolver(HttpClientService http) {
        this.http = http;
    }

    private static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    @Override
    public Set<String> siteHosts(String nodeUuid) {
        try {
            return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, EDIT, null, session -> {
                JCRSiteNode site = session.getNodeByIdentifier(nodeUuid).getResolveSite();
                Set<String> hosts = new HashSet<>();
                if (site != null) {
                    site.getAllServerNames().forEach(name -> hosts.add(name.toLowerCase(Locale.ROOT)));
                }
                return hosts;
            });
        } catch (RepositoryException e) {
            logger.debug("No site for node {}", nodeUuid, e);
            return Set.of();
        }
    }

    @Override
    public LinksInspector.Reach internal(String pathOrUuid) {
        try {
            if (!exists(EDIT, pathOrUuid)) {
                return LinksInspector.Reach.MISSING;
            }
            return exists(LIVE, pathOrUuid) ? LinksInspector.Reach.FOUND : LinksInspector.Reach.NOT_PUBLISHED;
        } catch (RepositoryException e) {
            logger.debug("Cannot resolve {}", pathOrUuid, e);
            return LinksInspector.Reach.FOUND;
        }
    }

    private static boolean exists(String workspace, String pathOrUuid) throws RepositoryException {
        return JCRTemplate.getInstance()
                .doExecuteWithSystemSessionAsUser(null, workspace, null, session -> exists(session, pathOrUuid));
    }

    private static boolean exists(JCRSessionWrapper session, String pathOrUuid) throws RepositoryException {
        if (UUID.matcher(pathOrUuid).matches()) {
            try {
                session.getNodeByIdentifier(pathOrUuid);
                return true;
            } catch (ItemNotFoundException e) {
                return false;
            }
        }
        try {
            return session.nodeExists(pathOrUuid);
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    @Override
    public Map<String, Integer> external(Set<String> urls) {
        ExecutorService pool = Executors.newFixedThreadPool(PARALLEL, runnable -> {
            Thread thread = new Thread(runnable, "content-governance-links");
            thread.setDaemon(true);
            return thread;
        });
        try {
            Map<String, CompletableFuture<Integer>> futures = new LinkedHashMap<>();
            for (String url : urls) {
                futures.put(url, CompletableFuture.supplyAsync(() -> status(url), pool));
            }
            Map<String, Integer> statuses = new LinkedHashMap<>();
            futures.forEach((url, future) -> {
                Integer status = future.join();
                if (status != null) {
                    statuses.put(url, status);
                }
            });
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }

    private Integer status(String url) {
        URI uri;
        try {
            uri = URI.create(url.replace(" ", "%20"));
        } catch (IllegalArgumentException e) {
            return 0;
        }
        if (uri.getHost() == null) {
            return null;
        }
        try {
            int status = send("HEAD", uri);
            return status == 405 || status == 501 ? send("GET", uri) : status;
        } catch (SsrfProtectionDnsResolver.SsrfBlockedException e) {
            return null;
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    private int send(String method, URI uri) throws IOException {
        HttpUriRequestBase request = new HttpUriRequestBase(method, uri);
        CloseableHttpClient client = http.getHttpClient(uri.toString());
        request.setConfig(http.getRequestConfigBuilder(client)
                .setRedirectsEnabled(false)
                .setConnectTimeout(TIMEOUT)
                .setResponseTimeout(TIMEOUT)
                .build());
        request.setHeader(HttpHeaders.USER_AGENT, "Jahia-Content-Governance");
        try (CloseableHttpResponse response = client.execute(request)) {
            return response.getCode();
        }
    }
}
