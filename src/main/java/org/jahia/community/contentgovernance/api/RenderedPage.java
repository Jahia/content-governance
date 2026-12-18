package org.jahia.community.contentgovernance.api;

import java.util.Objects;

public record RenderedPage(String html, String failure) {

    public static final RenderedPage NONE = new RenderedPage(null, "Not rendered");

    public static RenderedPage rendered(String html) {
        return new RenderedPage(Objects.requireNonNull(html), null);
    }

    public static RenderedPage failed(String failure) {
        return new RenderedPage(null, Objects.requireNonNull(failure));
    }

    public boolean isRendered() {
        return html != null;
    }
}
