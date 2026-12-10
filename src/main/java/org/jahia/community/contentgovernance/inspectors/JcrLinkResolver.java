package org.jahia.community.contentgovernance.inspectors;

import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.ItemNotFoundException;
import javax.jcr.RepositoryException;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/** Resolves links in the repository, as the system user, and requests external addresses. */
final class JcrLinkResolver implements LinksInspector.Resolver {

    private static final Logger logger = LoggerFactory.getLogger(JcrLinkResolver.class);
    private static final String EDIT = "default";
    private static final String LIVE = "live";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final int PARALLEL = 4;
    private static final Pattern UUID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    @Override
    public Set<String> siteHosts(String nodeUuid) {
        try {
            return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, EDIT, null,
                    session -> {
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
            return exists(LIVE, pathOrUuid) ? LinksInspector.Reach.FOUND
                    : LinksInspector.Reach.NOT_PUBLISHED;
        } catch (RepositoryException e) {
            logger.debug("Cannot resolve {}", pathOrUuid, e);
            return LinksInspector.Reach.FOUND;
        }
    }

    private static boolean exists(String workspace, String pathOrUuid) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, workspace, null,
                session -> exists(session, pathOrUuid));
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
        HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER).build();
        ExecutorService pool = Executors.newFixedThreadPool(PARALLEL, runnable -> {
            Thread thread = new Thread(runnable, "content-governance-links");
            thread.setDaemon(true);
            return thread;
        });
        try {
            Map<String, CompletableFuture<Integer>> futures = new LinkedHashMap<>();
            for (String url : urls) {
                futures.put(url, CompletableFuture.supplyAsync(() -> status(client, url), pool));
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

    /** The status of an address, 0 when it does not answer, or null when its host is not public. */
    private static Integer status(HttpClient client, String url) {
        URI uri;
        try {
            uri = URI.create(url.replace(" ", "%20"));
        } catch (IllegalArgumentException e) {
            return 0;
        }
        if (uri.getHost() == null || !isPublicHost(uri.getHost())) {
            return null;
        }
        try {
            int status = send(client, uri, "HEAD");
            return status == 405 || status == 501 ? send(client, uri, "GET") : status;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    private static int send(HttpClient client, URI uri, String method) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri).method(method, HttpRequest.BodyPublishers.noBody())
                .timeout(TIMEOUT).header("User-Agent", "Jahia-Content-Governance").build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        response.body().close();
        return response.statusCode();
    }

    static boolean isPublicHost(String host) {
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            return addresses.length > 0 && List.of(addresses).stream().allMatch(JcrLinkResolver::isPublic);
        } catch (UnknownHostException e) {
            // The request then fails, and the link is reported as unreachable.
            return true;
        }
    }

    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            return first != 0 && !(first == 100 && second >= 64 && second <= 127);
        }
        return address instanceof Inet6Address && (bytes[0] & 0xfe) != 0xfc;
    }
}
