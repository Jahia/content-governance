package org.jahia.community.contentgovernance.geo;

import com.sun.net.httpserver.HttpServer;
import org.jahia.community.contentgovernance.geo.util.FetchGuard;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A site served on 127.0.0.1 for the checks that fetch files over HTTP (robots.txt, llms.txt, sitemaps). Its base
 * is trusted by {@link FetchGuard} while it runs, the way PUBLIC_BASE_URL trusts a configured base, and no longer
 * once it is closed. A path it was not given answers 404.
 */
public final class LocalSite implements AutoCloseable {

    private final HttpServer server;
    private final Map<String, Object[]> files = new ConcurrentHashMap<>();
    private final List<String> requested = new ArrayList<>();

    public LocalSite() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            synchronized (requested) {
                requested.add(path);
            }
            Object[] file = files.getOrDefault(path, new Object[]{404, "text/plain", "not found"});
            byte[] body = ((String) file[2]).getBytes(StandardCharsets.UTF_8);
            if (file[1] != null) {
                exchange.getResponseHeaders().add("Content-Type", (String) file[1]);
            }
            exchange.sendResponseHeaders((Integer) file[0], body.length == 0 ? -1 : body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        FetchGuard.trustBase(base());
    }

    /** {@code http://127.0.0.1:<port>}, with no trailing slash. */
    public String base() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** Serves {@code body} at {@code path} with {@code status}. */
    public LocalSite serve(String path, int status, String contentType, String body) {
        files.put(path, new Object[]{status, contentType, body});
        return this;
    }

    public LocalSite serve(String path, String body) {
        return serve(path, 200, "text/plain", body);
    }

    /** The paths asked for, in order. */
    public List<String> requested() {
        synchronized (requested) {
            return new ArrayList<>(requested);
        }
    }

    @Override
    public void close() {
        FetchGuard.trustBase("");
        server.stop(0);
    }
}
