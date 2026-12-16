package org.jahia.community.contentgovernance.core;

import java.io.BufferedReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.servlet.DispatcherType;
import javax.servlet.ServletContext;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import org.jahia.bin.listeners.JahiaContextLoaderListener;

final class RenderRequest {

    private static final String UTF_8 = StandardCharsets.UTF_8.name();

    private final RequestUrl url;
    private final String servletPath;
    private final String pathInfo;
    private final Locale locale;
    private final Principal user;
    private final Map<String, Object> attributes = new ConcurrentHashMap<>();
    private final StringWriter body = new StringWriter();
    private final PrintWriter writer = new PrintWriter(body);
    private HttpSession session;
    private int status = HttpServletResponse.SC_OK;

    RenderRequest(RequestUrl url, String servletPath, String pathInfo, Locale locale, Principal user) {
        this.url = url;
        this.servletPath = servletPath;
        this.pathInfo = pathInfo;
        this.locale = locale;
        this.user = user;
    }

    HttpServletRequest request() {
        return proxy(HttpServletRequest.class, this::onRequest);
    }

    HttpServletResponse response() {
        return proxy(HttpServletResponse.class, this::onResponse);
    }

    String body() {
        writer.flush();
        return body.toString();
    }

    int status() {
        return status;
    }

    String requestUri() {
        return url.contextPath() + servletPath + pathInfo;
    }

    private Object onRequest(Object proxy, Method method, Object[] args) {
        return switch (method.getName()) {
            case "getAttribute" -> attributes.get(args[0]);
            case "getAttributeNames" -> Collections.enumeration(List.copyOf(attributes.keySet()));
            case "setAttribute" -> put(attributes, args);
            case "removeAttribute" -> remove(attributes, args);
            case "getSession" -> session(args == null || args.length == 0 || (Boolean) args[0]);
            case "getServletContext" -> servletContext();
            case "getRequestDispatcher" ->
                servletContext()
                        .getRequestDispatcher(
                                ((String) args[0]).startsWith("/") ? (String) args[0] : servletPath + "/" + args[0]);
            case "getDispatcherType" -> DispatcherType.REQUEST;
            case "getReader" -> new BufferedReader(new StringReader(""));
            case "getMethod" -> "GET";
            case "getProtocol" -> "HTTP/1.1";
            case "getScheme" -> url.scheme();
            case "isSecure" -> "https".equals(url.scheme());
            case "getServerName", "getLocalName" -> url.serverName();
            case "getServerPort", "getLocalPort" -> url.serverPort();
            case "getRemoteAddr", "getRemoteHost", "getLocalAddr" -> "127.0.0.1";
            case "getContextPath" -> url.contextPath();
            case "getServletPath" -> servletPath;
            case "getPathInfo" -> pathInfo;
            case "getRequestURI" -> requestUri();
            case "getRequestURL" -> new StringBuffer(url.origin() + requestUri());
            case "getLocale" -> locale;
            case "getLocales" -> Collections.enumeration(List.of(locale));
            case "getCharacterEncoding" -> UTF_8;
            case "getUserPrincipal" -> user;
            case "getRemoteUser" -> user == null ? null : user.getName();
            case "toString" -> "RenderRequest[" + requestUri() + "]";
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> defaultValue(method.getReturnType());
        };
    }

    private Object onResponse(Object proxy, Method method, Object[] args) {
        return switch (method.getName()) {
            case "getWriter" -> writer;
            case "getStatus" -> status;
            case "setStatus", "sendError" -> {
                status = (Integer) args[0];
                yield null;
            }
            case "sendRedirect" -> {
                status = HttpServletResponse.SC_FOUND;
                yield null;
            }
            case "getCharacterEncoding" -> UTF_8;
            case "getBufferSize" -> 0;
            case "getLocale" -> locale;
            case "encodeURL", "encodeUrl", "encodeRedirectURL", "encodeRedirectUrl" -> args[0];
            case "toString" -> "RenderResponse[" + status + "]";
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> defaultValue(method.getReturnType());
        };
    }

    private HttpSession session(boolean create) {
        if (session == null && create) {
            String id = UUID.randomUUID().toString();
            Map<String, Object> sessionAttributes = new ConcurrentHashMap<>();
            session = proxy(HttpSession.class, (proxy, method, args) -> switch (method.getName()) {
                case "getId" -> id;
                case "getAttribute", "getValue" -> sessionAttributes.get(args[0]);
                case "getAttributeNames" -> Collections.enumeration(List.copyOf(sessionAttributes.keySet()));
                case "setAttribute", "putValue" -> put(sessionAttributes, args);
                case "removeAttribute", "removeValue" -> remove(sessionAttributes, args);
                case "getServletContext" -> servletContext();
                case "isNew" -> true;
                case "toString" -> "RenderSession[" + id + "]";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> defaultValue(method.getReturnType());
            });
        }
        return session;
    }

    private static Object put(Map<String, Object> attributes, Object[] args) {
        if (args[1] == null) {
            attributes.remove(args[0]);
        } else {
            attributes.put((String) args[0], args[1]);
        }
        return null;
    }

    private static Object remove(Map<String, Object> attributes, Object[] args) {
        attributes.remove(args[0]);
        return null;
    }

    private static ServletContext servletContext() {
        return JahiaContextLoaderListener.getServletContext();
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return -1;
        }
        if (type == long.class) {
            return -1L;
        }
        if (type == Enumeration.class) {
            return Collections.emptyEnumeration();
        }
        if (type == Map.class) {
            return Map.of();
        }
        if (type == Collection.class) {
            return List.of();
        }
        return null;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(RenderRequest.class.getClassLoader(), new Class<?>[] {type}, handler));
    }
}
