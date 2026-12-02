package org.jahia.community.contentgovernance.geo.servlet;

import org.json.JSONObject;
import org.mockito.ArgumentCaptor;

import javax.servlet.ReadListener;
import javax.servlet.ServletInputStream;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * One request to a servlet and the answer it wrote, as the browser of the dashboard or the drawer sends it: a
 * same-origin call with exactly {@code application/json}.
 *
 * <p>{@link #status()} fails when the servlet set a status twice, because a helper that answers and then lets
 * the caller go on writes two responses to one request, which is the mistake the convention of
 * {@link GeoServlet} exists to prevent.</p>
 */
final class Exchange {

    final HttpServletRequest req = mock(HttpServletRequest.class);
    final HttpServletResponse resp = mock(HttpServletResponse.class);
    private final StringWriter written = new StringWriter();

    private Exchange() {
        try {
            when(resp.getWriter()).thenReturn(new PrintWriter(written, true));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A same-origin POST of this JSON body. */
    static Exchange post(JSONObject body) {
        return post("application/json", body.toString());
    }

    /** A POST of this body with this content type, and no header that marks it as cross-site. */
    static Exchange post(String contentType, String body) {
        Exchange e = new Exchange();
        when(e.req.getMethod()).thenReturn("POST");
        when(e.req.getContentType()).thenReturn(contentType);
        try {
            when(e.req.getInputStream()).thenReturn(stream(body.getBytes(StandardCharsets.UTF_8)));
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        return e;
    }

    /** A GET with these query parameters, given as name, value, name, value. */
    static Exchange get(String... parameters) {
        Exchange e = new Exchange();
        when(e.req.getMethod()).thenReturn("GET");
        for (int i = 0; i + 1 < parameters.length; i += 2) {
            when(e.req.getParameter(parameters[i])).thenReturn(parameters[i + 1]);
        }
        return e;
    }

    /** Adds a request header. */
    Exchange header(String name, String value) {
        when(req.getHeader(name)).thenReturn(value);
        return this;
    }

    /** The one status the servlet answered with; fails when it set none, or more than one. */
    int status() {
        ArgumentCaptor<Integer> status = ArgumentCaptor.forClass(Integer.class);
        verify(resp).setStatus(status.capture());
        return status.getValue();
    }

    /** The body the servlet wrote, as JSON. */
    JSONObject json() {
        return new JSONObject(written.toString());
    }

    /** The error message of a refusal. */
    String error() {
        return json().getString("error");
    }

    /** True when the servlet wrote nothing at all. */
    boolean answered() {
        return !written.toString().isEmpty();
    }

    static ServletInputStream stream(byte[] bytes) {
        ByteArrayInputStream in = new ByteArrayInputStream(bytes);
        return new ServletInputStream() {
            @Override
            public int read() {
                return in.read();
            }

            @Override
            public int read(byte[] b, int off, int len) {
                return in.read(b, off, len);
            }

            @Override
            public boolean isFinished() {
                return in.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(ReadListener listener) {
                // Synchronous reads only.
            }
        };
    }
}
