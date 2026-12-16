package org.jahia.community.contentgovernance.core;

import javax.servlet.http.HttpServletRequest;

public record RequestUrl(String scheme, String serverName, int serverPort, String contextPath) {

    public static RequestUrl of(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        return new RequestUrl(
                request.getScheme(), request.getServerName(), request.getServerPort(), request.getContextPath());
    }

    String origin() {
        boolean defaultPort = serverPort <= 0
                || ("http".equals(scheme) && serverPort == 80)
                || ("https".equals(scheme) && serverPort == 443);
        return scheme + "://" + serverName + (defaultPort ? "" : ":" + serverPort);
    }
}
