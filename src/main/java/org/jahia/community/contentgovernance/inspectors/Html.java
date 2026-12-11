package org.jahia.community.contentgovernance.inspectors;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** A tolerant parser for the HTML of a rich text: elements, attributes and text, no CSS and no script. */
final class Html {

    private static final Set<String> VOID = Set.of(
            "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track",
            "wbr");
    private static final Set<String> RAW = Set.of("script", "style", "textarea", "title");
    private static final Set<String> BLOCKS = Set.of(
            "address",
            "article",
            "aside",
            "blockquote",
            "caption",
            "dd",
            "details",
            "div",
            "dl",
            "dt",
            "figcaption",
            "figure",
            "footer",
            "form",
            "h1",
            "h2",
            "h3",
            "h4",
            "h5",
            "h6",
            "header",
            "hr",
            "li",
            "main",
            "nav",
            "ol",
            "p",
            "pre",
            "section",
            "summary",
            "table",
            "tbody",
            "td",
            "tfoot",
            "th",
            "thead",
            "tr",
            "ul");
    private static final Map<String, String> ENTITIES = Map.ofEntries(
            Map.entry("amp", "&"),
            Map.entry("lt", "<"),
            Map.entry("gt", ">"),
            Map.entry("quot", "\""),
            Map.entry("apos", "'"),
            Map.entry("nbsp", " "),
            Map.entry("rsquo", "’"),
            Map.entry("lsquo", "‘"),
            Map.entry("rdquo", "”"),
            Map.entry("ldquo", "“"),
            Map.entry("laquo", "«"),
            Map.entry("raquo", "»"),
            Map.entry("hellip", "…"),
            Map.entry("ndash", "–"),
            Map.entry("mdash", "—"),
            Map.entry("copy", "©"),
            Map.entry("reg", "®"),
            Map.entry("euro", "€"),
            Map.entry("oelig", "œ"),
            Map.entry("aelig", "æ"),
            Map.entry("szlig", "ß"),
            Map.entry("ccedil", "ç"),
            Map.entry("ntilde", "ñ"),
            Map.entry("agrave", "à"),
            Map.entry("aacute", "á"),
            Map.entry("acirc", "â"),
            Map.entry("auml", "ä"),
            Map.entry("atilde", "ã"),
            Map.entry("egrave", "è"),
            Map.entry("eacute", "é"),
            Map.entry("ecirc", "ê"),
            Map.entry("euml", "ë"),
            Map.entry("igrave", "ì"),
            Map.entry("iacute", "í"),
            Map.entry("icirc", "î"),
            Map.entry("iuml", "ï"),
            Map.entry("ograve", "ò"),
            Map.entry("oacute", "ó"),
            Map.entry("ocirc", "ô"),
            Map.entry("ouml", "ö"),
            Map.entry("otilde", "õ"),
            Map.entry("ugrave", "ù"),
            Map.entry("uacute", "ú"),
            Map.entry("ucirc", "û"),
            Map.entry("uuml", "ü"),
            Map.entry("yuml", "ÿ"));
    private static final int SNIPPET = 200;

    private Html() {}

    static final class Element {
        final String tag;
        final Map<String, String> attributes;
        final List<Object> children = new ArrayList<>();

        Element(String tag, Map<String, String> attributes) {
            this.tag = tag;
            this.attributes = attributes;
        }

        String attr(String name) {
            return attributes.get(name);
        }

        boolean has(String name) {
            return attributes.containsKey(name);
        }

        List<Element> find(String... tags) {
            Set<String> wanted = Set.of(tags);
            List<Element> found = new ArrayList<>();
            collect(this, wanted, found);
            return found;
        }

        private static void collect(Element parent, Set<String> wanted, List<Element> found) {
            for (Object child : parent.children) {
                if (child instanceof Element element) {
                    if (wanted.contains(element.tag)) {
                        found.add(element);
                    }
                    collect(element, wanted, found);
                }
            }
        }

        String text() {
            StringBuilder text = new StringBuilder();
            appendText(this, text);
            return text.toString().replaceAll("[\\s ]+", " ").strip();
        }

        private static void appendText(Element element, StringBuilder text) {
            for (Object child : element.children) {
                if (child instanceof String string) {
                    text.append(string);
                } else if (child instanceof Element nested && !RAW.contains(nested.tag)) {
                    boolean block = BLOCKS.contains(nested.tag) || nested.tag.equals("br");
                    if (block) {
                        text.append(' ');
                    }
                    appendText(nested, text);
                    if (block) {
                        text.append(' ');
                    }
                }
            }
        }

        String opening() {
            StringBuilder tag = new StringBuilder("<").append(this.tag);
            attributes.forEach((name, value) ->
                    tag.append(' ').append(name).append("=\"").append(value).append('"'));
            tag.append('>');
            return tag.length() > SNIPPET ? tag.substring(0, SNIPPET - 1) + "…" : tag.toString();
        }

        int level() {
            return tag.length() == 2 && tag.charAt(0) == 'h' && tag.charAt(1) >= '1' && tag.charAt(1) <= '6'
                    ? tag.charAt(1) - '0'
                    : 0;
        }
    }

    record Block(String tag, String text) {}

    static Element parse(String html) {
        Element root = new Element("#root", Map.of());
        Deque<Element> open = new ArrayDeque<>();
        open.push(root);
        int i = 0;
        int length = html.length();
        while (i < length) {
            int lt = html.indexOf('<', i);
            if (lt < 0) {
                open.peek().children.add(decode(html.substring(i)));
                break;
            }
            if (lt > i) {
                open.peek().children.add(decode(html.substring(i, lt)));
            }
            if (html.startsWith("<!--", lt)) {
                int end = html.indexOf("-->", lt + 4);
                i = end < 0 ? length : end + 3;
            } else if (html.startsWith("</", lt)) {
                int end = html.indexOf('>', lt);
                String name = (end < 0 ? html.substring(lt + 2) : html.substring(lt + 2, end))
                        .strip()
                        .toLowerCase(Locale.ROOT);
                close(open, name);
                i = end < 0 ? length : end + 1;
            } else if (lt + 1 < length && Character.isLetter(html.charAt(lt + 1))) {
                i = startTag(html, lt, open);
            } else if (lt + 1 < length && (html.charAt(lt + 1) == '!' || html.charAt(lt + 1) == '?')) {
                int end = html.indexOf('>', lt);
                i = end < 0 ? length : end + 1;
            } else {
                open.peek().children.add("<");
                i = lt + 1;
            }
        }
        return root;
    }

    private static int startTag(String html, int lt, Deque<Element> open) {
        int length = html.length();
        int i = lt + 1;
        int nameStart = i;
        while (i < length
                && !Character.isWhitespace(html.charAt(i))
                && html.charAt(i) != '>'
                && html.charAt(i) != '/') {
            i++;
        }
        String name = html.substring(nameStart, i).toLowerCase(Locale.ROOT);
        Map<String, String> attributes = new LinkedHashMap<>();
        boolean selfClosing = false;
        while (i < length) {
            char c = html.charAt(i);
            if (c == '>') {
                i++;
                break;
            }
            if (c == '/' || Character.isWhitespace(c)) {
                selfClosing = c == '/';
                i++;
                continue;
            }
            int attrStart = i;
            while (i < length && !Character.isWhitespace(html.charAt(i)) && "=>/".indexOf(html.charAt(i)) < 0) {
                i++;
            }
            String attr = html.substring(attrStart, i).toLowerCase(Locale.ROOT);
            while (i < length && Character.isWhitespace(html.charAt(i))) {
                i++;
            }
            String value = "";
            if (i < length && html.charAt(i) == '=') {
                i++;
                while (i < length && Character.isWhitespace(html.charAt(i))) {
                    i++;
                }
                if (i < length && (html.charAt(i) == '"' || html.charAt(i) == '\'')) {
                    char quote = html.charAt(i);
                    int end = html.indexOf(quote, i + 1);
                    end = end < 0 ? length : end;
                    value = html.substring(i + 1, end);
                    i = Math.min(length, end + 1);
                } else {
                    int valueStart = i;
                    while (i < length && !Character.isWhitespace(html.charAt(i)) && html.charAt(i) != '>') {
                        i++;
                    }
                    value = html.substring(valueStart, i);
                }
            }
            selfClosing = false;
            attributes.putIfAbsent(attr, decode(value));
        }
        closeImplied(open, name);
        Element element = new Element(name, attributes);
        open.peek().children.add(element);
        if (RAW.contains(name)) {
            int end = html.toLowerCase(Locale.ROOT).indexOf("</" + name, i);
            end = end < 0 ? length : end;
            element.children.add(
                    name.equals("title") || name.equals("textarea")
                            ? decode(html.substring(i, end))
                            : html.substring(i, end));
            int close = html.indexOf('>', end);
            return close < 0 ? length : close + 1;
        }
        if (!VOID.contains(name) && !selfClosing) {
            open.push(element);
        }
        return i;
    }

    private static void closeImplied(Deque<Element> open, String name) {
        String top = open.peek().tag;
        boolean closes = switch (name) {
            case "p" -> top.equals("p");
            case "li" -> top.equals("li");
            case "td", "th" -> top.equals("td") || top.equals("th");
            case "tr" -> top.equals("tr") || top.equals("td") || top.equals("th");
            case "dt", "dd" -> top.equals("dt") || top.equals("dd");
            case "option" -> top.equals("option");
            default -> false;
        };
        if (closes) {
            if (name.equals("tr") && !top.equals("tr")) {
                open.pop();
            }
            open.pop();
        } else if (top.equals("p") && BLOCKS.contains(name)) {
            open.pop();
        }
    }

    private static void close(Deque<Element> open, String name) {
        for (Element element : open) {
            if (element.tag.equals(name)) {
                while (open.peek() != element) {
                    open.pop();
                }
                open.pop();
                return;
            }
        }
    }

    static String decode(String text) {
        int amp = text.indexOf('&');
        if (amp < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (amp >= 0) {
            out.append(text, i, amp);
            int semicolon = text.indexOf(';', amp);
            String entity = semicolon < 0 || semicolon - amp > 10 ? null : text.substring(amp + 1, semicolon);
            String decoded = entity == null ? null : entity(entity);
            if (decoded == null) {
                out.append('&');
                i = amp + 1;
            } else {
                out.append(decoded);
                i = semicolon + 1;
            }
            amp = text.indexOf('&', i);
        }
        return out.append(text.substring(i)).toString();
    }

    private static String entity(String name) {
        try {
            if (name.startsWith("#x") || name.startsWith("#X")) {
                return new String(Character.toChars(Integer.parseInt(name.substring(2), 16)));
            }
            if (name.startsWith("#")) {
                return new String(Character.toChars(Integer.parseInt(name.substring(1))));
            }
        } catch (IllegalArgumentException e) {
            return null;
        }
        String decoded = ENTITIES.get(name);
        if (decoded == null && !name.isEmpty() && Character.isUpperCase(name.charAt(0))) {
            decoded = ENTITIES.get(name.toLowerCase(Locale.ROOT));
            return decoded == null ? null : decoded.toUpperCase(Locale.ROOT);
        }
        return decoded;
    }

    static List<Block> blocks(Element root) {
        List<Block> blocks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        walk(root, "p", current, blocks);
        flush("p", current, blocks);
        return blocks;
    }

    private static void walk(Element element, String blockTag, StringBuilder current, List<Block> blocks) {
        for (Object child : element.children) {
            if (child instanceof String string) {
                current.append(string);
            } else if (child instanceof Element nested && !RAW.contains(nested.tag)) {
                if (nested.tag.equals("br")) {
                    current.append(' ');
                } else if (BLOCKS.contains(nested.tag)) {
                    flush(blockTag, current, blocks);
                    walk(nested, nested.tag, current, blocks);
                    flush(nested.tag, current, blocks);
                } else {
                    walk(nested, blockTag, current, blocks);
                }
            }
        }
    }

    private static void flush(String tag, StringBuilder current, List<Block> blocks) {
        String text = current.toString().replaceAll("[\\s ]+", " ").strip();
        if (!text.isEmpty()) {
            blocks.add(new Block(tag, text));
        }
        current.setLength(0);
    }
}
