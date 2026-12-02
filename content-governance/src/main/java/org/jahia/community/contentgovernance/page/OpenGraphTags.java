package org.jahia.community.contentgovernance.page;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The problems of the Open Graph tags of a page, which {@code seo.openGraph} reports: a tag that the protocol
 * needs and the page lacks, an {@code og:url} that is relative or a preview URL, and an image size that is not a
 * whole number. Example: {@code og:image:width} {@code 1728px}.
 *
 * <p>The page check renders the page in the edit workspace, where a template that builds {@code og:url} from the
 * request writes the preview URL of the page itself: the live page then writes its live URL. Only a preview URL
 * of another address is a problem.</p>
 *
 * <p>Thread safety: stateless.</p>
 */
final class OpenGraphTags {

    /** The tags that a social network reads for the card of a page, in the order of the findings. */
    static final String OG_URL = "og:url";
    static final List<String> NEEDED = List.of("og:title", "og:description", "og:type", "og:image", OG_URL);
    private static final String PROPERTY = "property";
    private static final List<String> SIZES = List.of("og:image:width", "og:image:height");
    private static final Pattern WHOLE_NUMBER = Pattern.compile("\\d+");
    /** A URL of the edit workspace, and the path of the content it renders. */
    private static final Pattern PREVIEW = Pattern.compile("/cms/(?:render|editframe|edit)/default/[^/]+(/.*?)(?:\\.html)?$");
    private static final String TAG = "tag";

    private OpenGraphTags() {
    }

    /**
     * @param html the HTML of a whole page
     * @param path the path of the page that the HTML renders, such as {@code /sites/luxe/home}
     * @return the problems, in the order of {@link #NEEDED}, then {@code og:url}, then the sizes of the image
     */
    static List<Family.Hit> problems(Document html, String path) {
        List<Family.Hit> out = new ArrayList<>();
        for (String property : NEEDED) {
            if (SeoChecks.meta(html, PROPERTY, property).isEmpty()) {
                out.add(Family.worded("missingTag", "The page has no " + property + " tag", null, TAG, property));
            }
        }
        String url = SeoChecks.meta(html, PROPERTY, OG_URL);
        if (!url.isEmpty() && !isAbsolute(url)) {
            out.add(Family.worded("relativeUrl", "The og:url tag is not an absolute URL", url, TAG, OG_URL));
        } else if (!url.isEmpty() && isPreview(url) && !isPreviewOf(url, path)) {
            out.add(Family.worded("previewUrl", "The og:url tag points to a preview URL", url, TAG, OG_URL));
        }
        for (Element meta : html.select("meta[property]")) {
            String property = meta.attr(PROPERTY).trim().toLowerCase(Locale.ROOT);
            String value = meta.attr("content").trim();
            if (SIZES.contains(property) && !WHOLE_NUMBER.matcher(value).matches()) {
                out.add(Family.worded("notWholeNumber", "The " + property + " tag is not a whole number", value,
                        TAG, property, "value", value));
            }
        }
        return out;
    }

    /** True for a URL with a scheme and a host, such as {@code https://luxe.example/home}. */
    static boolean isAbsolute(String url) {
        try {
            URI uri = new URI(url.trim());
            return uri.isAbsolute() && uri.getHost() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /** True for a URL of the edit workspace, such as {@code /cms/render/default/en/sites/luxe/home.html}. */
    static boolean isPreview(String url) {
        return PREVIEW.matcher(pathOf(url)).find();
    }

    /** True for the preview URL of the content at the path, which the edit workspace writes for the page itself. */
    static boolean isPreviewOf(String url, String path) {
        Matcher matcher = PREVIEW.matcher(pathOf(url));
        return path != null && matcher.find() && matcher.group(1).equals(path);
    }

    /** The path of a URL, without its query and its fragment, or the text itself when it does not parse. */
    static String pathOf(String url) {
        try {
            String path = new URI(url.trim()).getRawPath();
            return path == null ? "" : path;
        } catch (URISyntaxException e) {
            int end = url.indexOf('?') >= 0 ? url.indexOf('?') : url.length();
            return url.substring(0, end);
        }
    }
}
