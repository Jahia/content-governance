package org.jahia.community.contentgovernance.geo.check;

import org.json.JSONObject;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Whether one page is listed in the llms.txt and in the llms-full.txt that cover it, as the {@code llms} module
 * publishes them. Content Governance only reads the files: the llms module writes them.
 *
 * <p>A page is covered by the files of the site and by those of each section above it (a page of the site that holds
 * files of its own). It is listed in llms.txt when one of these files links to it ({@code - [Title](url)}), and in
 * llms-full.txt when one of them carries its {@code Source: url} line. A link to the Markdown version of the page
 * ({@code about.html.md}, {@code about.md}) counts as a link to the page. Example: {@code /home/about.html} is listed
 * by {@code - [About](https://www.example.com/home/about.md)}.</p>
 *
 * <p>Pure: no repository access, so it is tested without a Jahia. Thread-safe.</p>
 */
public final class LlmsListing {

    private static final String SOURCE_PREFIX = "Source:";
    /** The text the llms module puts in a new file: its URL answers 404, so it is no file. */
    private static final String PLACEHOLDER = "# Title";
    private static final String HTML = ".html";
    private static final String MD = ".md";

    private LlmsListing() {
    }

    /**
     * The files of one node: the site, or a section page that holds files of its own.
     *
     * @param holder the JCR path of the node that holds the files
     * @param title  the title of a section page, or null for the site
     * @param llms   the stored llms.txt ({@code j:llms}), or null
     * @param full   the stored llms-full.txt ({@code j:llmsFull}), or null
     */
    public record Files(String holder, String title, String llms, String full) {
    }

    /**
     * Where a page stands in the files that cover it.
     *
     * @param files    the files of the nodes from the page up to the site, nearest first
     * @param pagePath the public path of the page, such as {@code /home/about.html}
     * @return {@code {llms: {served, listed, section?}, llmsFull: {served, listed, section?}}}: {@code served} is false
     *     when no file covers the page, {@code section} names the section whose file lists the page, absent for the site
     */
    public static JSONObject of(List<Files> files, String pagePath) {
        JSONObject out = new JSONObject();
        out.put("llms", listing(files, pagePath, false));
        out.put("llmsFull", listing(files, pagePath, true));
        return out;
    }

    private static JSONObject listing(List<Files> files, String pagePath, boolean full) {
        String page = normalize(pagePath);
        UnaryOperator<String> addressOf = full ? LlmsListing::sourceOf : LlmsListing::linkOf;
        boolean served = false;
        Files listing = null;
        for (int i = 0; i < files.size() && listing == null; i++) {
            Files file = files.get(i);
            String text = full ? file.full() : file.llms();
            if (isFile(text)) {
                served = true;
                listing = page != null && lists(text, page, addressOf) ? file : null;
            }
        }
        JSONObject out = new JSONObject();
        out.put("served", served);
        out.put("listed", listing != null);
        if (listing != null && listing.title() != null) {
            out.put("section", listing.title());
        }
        return out;
    }

    /** Whether a stored text is a file that the llms module serves: not empty, and not its placeholder. */
    static boolean isFile(String text) {
        return text != null && !text.trim().isEmpty() && !PLACEHOLDER.equals(text.trim());
    }

    private static boolean lists(String text, String page, UnaryOperator<String> addressOf) {
        return text.lines().map(addressOf).anyMatch(address -> address != null && page.equals(normalize(address)));
    }

    /**
     * The address of a link line of llms.txt, {@code - [Title](url): description}.
     *
     * @param line a line of the file
     * @return the url, or null for a line that is no link
     */
    static String linkOf(String line) {
        String text = line.strip();
        if (!text.startsWith("-")) {
            return null;
        }
        text = text.substring(1).strip();
        int close = text.startsWith("[") ? text.indexOf("](") : -1;
        int end = close < 0 ? -1 : text.indexOf(')', close + 2);
        if (end < 0) {
            return null;
        }
        String inside = text.substring(close + 2, end).strip();
        int space = inside.indexOf(' ');
        return space < 0 ? inside : inside.substring(0, space);
    }

    /**
     * The address of the line that opens a page in llms-full.txt, {@code Source: url}.
     *
     * @param line a line of the file
     * @return the url, or null for any other line
     */
    static String sourceOf(String line) {
        String text = line.strip();
        if (!text.startsWith(SOURCE_PREFIX)) {
            return null;
        }
        String address = text.substring(SOURCE_PREFIX.length()).strip();
        return address.isEmpty() || address.indexOf(' ') >= 0 ? null : address;
    }

    /**
     * The path of an address as the files are compared on it: no scheme, host, query or fragment, and the page
     * rather than its Markdown version.
     *
     * @param url an absolute address or a path, or null
     * @return such as {@code /home/about.html} for {@code https://www.example.com/home/about.md?x=1}, or null
     */
    static String normalize(String url) {
        if (url == null || url.trim().isEmpty()) {
            return null;
        }
        String path = PublishedMap.pathOf(url);
        int cut = indexOfAny(path, '?', '#');
        if (cut >= 0) {
            path = path.substring(0, cut);
        }
        if (path.endsWith(HTML + MD)) {
            return path.substring(0, path.length() - MD.length());
        }
        if (path.endsWith(MD)) {
            return path.substring(0, path.length() - MD.length()) + HTML;
        }
        return path;
    }

    private static int indexOfAny(String text, char first, char second) {
        int a = text.indexOf(first);
        int b = text.indexOf(second);
        if (a < 0) {
            return b;
        }
        return b < 0 ? a : Math.min(a, b);
    }
}
