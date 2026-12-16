package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.CheckGroup.VALUE;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Direction;
import org.jahia.community.contentgovernance.api.Inspector;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.IssueMessages;
import org.jahia.community.contentgovernance.api.Scope;
import org.jahia.community.contentgovernance.api.ServerInspector;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeVisitor;
import org.osgi.service.component.annotations.Component;

@Component(service = Inspector.class)
public class ReadabilityInspector implements ServerInspector {

    static final String GROUP_NODE_TYPE = "contentgovernance:readability";
    static final String FLESCH = "flesch";
    static final String LONG_PARAGRAPHS = "longParagraphs";
    static final String LONG_SENTENCES = "longSentences";
    static final String THIN_CONTENT = "thinContent";
    static final String HEADING_OUTLINE = "headingOutline";
    static final int MAX_SENTENCE_ISSUES = 50;
    static final String SENTENCE = "sentence";
    static final int MAX_SENTENCE = 2000;
    static final int QUOTED_WORDS = 10;
    static final int QUOTED_ENDS = 4;
    private static final String PARAGRAPH = "p";
    private static final String NOT_TEXT =
            "script, style, noscript, template, svg, canvas, iframe, object, embed, audio, video, select, textarea,"
                    + " button";
    private static final String CHROME = "header, nav, footer, aside, [role=banner], [role=navigation],"
            + " [role=contentinfo], [role=complementary], [role=search]";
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
            PARAGRAPH,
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

    private static final IssueMessages MESSAGES = Common.messages(ReadabilityInspector.class, "messages.readability");

    @Override
    public Set<String> groupNodeTypes() {
        return Set.of(GROUP_NODE_TYPE);
    }

    @Override
    public Scope scope() {
        return Scope.MAIN_RESOURCE;
    }

    @Override
    public List<String> checkIds() {
        return List.of(FLESCH, LONG_PARAGRAPHS, LONG_SENTENCES, THIN_CONTENT, HEADING_OUTLINE);
    }

    @Override
    public boolean readsRenderedPage() {
        return true;
    }

    @Override
    public Map<String, Direction> numericChecks() {
        return Map.of(
                FLESCH, Direction.MIN,
                LONG_PARAGRAPHS, Direction.MAX,
                LONG_SENTENCES, Direction.MAX,
                THIN_CONTENT, Direction.MIN,
                HEADING_OUTLINE, Direction.MAX);
    }

    // The message quotes a long sentence by its ends, and the data of the issue keeps it whole.
    @Override
    public IssueMessages messages() {
        return (issue, locale) -> {
            String sentence = issue.data().get(SENTENCE);
            if (sentence == null) {
                return MESSAGES.message(issue, locale);
            }
            Map<String, String> data = new HashMap<>(issue.data());
            data.put(SENTENCE, Text.byItsEnds(sentence, QUOTED_WORDS, QUOTED_ENDS));
            return MESSAGES.message(new Issue(issue.groupUuid(), issue.checkId(), issue.target(), data), locale);
        };
    }

    record Sentence(String text, int words) {}

    record Block(String tag, String text) {}

    record Measures(
            int words,
            int paragraphs,
            long average,
            int headings,
            long perSection,
            Integer score,
            List<Sentence> sentences) {}

    static Element scope(Document doc) {
        Element main = doc.selectFirst("main, [role=main]");
        Element root = (main == null ? doc.body() : main).clone();
        root.select(NOT_TEXT).remove();
        if (main == null) {
            root.select(CHROME).remove();
        }
        return root;
    }

    static Measures measure(Element scope, String language) {
        List<String> texts = new ArrayList<>();
        List<Sentence> sentences = new ArrayList<>();
        int paragraphs = 0;
        int paragraphWords = 0;
        for (Block block : blocks(scope)) {
            texts.add(block.text());
            if (block.tag().equals(PARAGRAPH)) {
                paragraphs++;
                paragraphWords += Text.wordCount(block.text(), language);
            }
            Text.sentences(block.text(), language)
                    .forEach(s -> sentences.add(new Sentence(s, Text.wordCount(s, language))));
        }
        String text = String.join("\n", texts);
        int words = Text.words(text, language).size();
        int headings = scope.getElementsByTag("h2").size();
        long average = paragraphs == 0 ? 0 : Math.round((double) paragraphWords / paragraphs);
        // Rounded up, so that a text of more words than its sections allow is reported.
        long perSection = (words + headings) / (headings + 1);
        return new Measures(
                words, paragraphs, average, headings, perSection, Text.readingEase(text, language), sentences);
    }

    static List<Block> blocks(Element root) {
        List<Block> blocks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        Deque<String> open = new ArrayDeque<>(List.of(PARAGRAPH));
        NodeVisitor visitor = new NodeVisitor() {
            @Override
            public void head(Node node, int depth) {
                if (node instanceof TextNode text) {
                    current.append(text.getWholeText());
                } else if (node instanceof Element element
                        && element.normalName().equals("br")) {
                    current.append(' ');
                } else if (node instanceof Element element && BLOCKS.contains(element.normalName())) {
                    flush(open.peek(), current, blocks);
                    open.push(element.normalName());
                }
            }

            @Override
            public void tail(Node node, int depth) {
                if (node instanceof Element element && BLOCKS.contains(element.normalName())) {
                    flush(open.pop(), current, blocks);
                }
            }
        };
        root.childNodes().forEach(child -> NodeTraversor.traverse(visitor, child));
        flush(PARAGRAPH, current, blocks);
        return blocks;
    }

    private static void flush(String tag, StringBuilder current, List<Block> blocks) {
        String text = current.toString().replaceAll("[\\s\u00A0]+", " ").strip();
        if (!text.isEmpty()) {
            blocks.add(new Block(tag, text));
        }
        current.setLength(0);
    }

    @Override
    public List<Issue> inspect(List<CheckGroup> groups, List<Subject> subjects) {
        Subject page = subjects.stream()
                .filter(subject -> subject.renderedPage().isRendered())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No rendered page to inspect"));
        Measures measures = measure(scope(Jsoup.parse(page.renderedPage().html())), Common.languageOf(page.language()));
        Target target = new Target(page.nodeUuid(), null, page.language(), Map.of());
        Integer score = measures.score();
        List<Issue> issues = new ArrayList<>();
        for (CheckGroup group : groups) {
            if (score != null && group.reports(FLESCH, score)) {
                issues.add(new Issue(group.uuid(), FLESCH, target, Map.of(VALUE, String.valueOf(score))));
            }
            if (group.reports(LONG_PARAGRAPHS, measures.average())) {
                issues.add(new Issue(
                        group.uuid(), LONG_PARAGRAPHS, target, Map.of(VALUE, String.valueOf(measures.average()))));
            }
            measures.sentences().stream()
                    .filter(s -> group.reports(LONG_SENTENCES, s.words()))
                    .limit(MAX_SENTENCE_ISSUES)
                    .forEach(s -> issues.add(new Issue(
                            group.uuid(),
                            LONG_SENTENCES,
                            target,
                            Map.of(VALUE, String.valueOf(s.words()), SENTENCE, Common.clip(s.text(), MAX_SENTENCE)))));
            if (group.reports(THIN_CONTENT, measures.words())) {
                issues.add(
                        new Issue(group.uuid(), THIN_CONTENT, target, Map.of(VALUE, String.valueOf(measures.words()))));
            }
            if (group.reports(HEADING_OUTLINE, measures.perSection())) {
                issues.add(new Issue(
                        group.uuid(),
                        HEADING_OUTLINE,
                        target,
                        Map.of(
                                VALUE,
                                String.valueOf(measures.perSection()),
                                "words",
                                String.valueOf(measures.words()),
                                "headings",
                                String.valueOf(measures.headings()))));
            }
        }
        return issues;
    }
}
