package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.CheckGroup.VALUE;

import java.util.ArrayList;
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
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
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
    private static final Set<String> UNREAD = Set.of("script", "style", "textarea", "title");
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

    private final TextFields fields;

    public ReadabilityInspector() {
        this(TextFields.DEFINITIONS);
    }

    ReadabilityInspector(TextFields fields) {
        this.fields = fields;
    }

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

    private record Sentence(Target target, String text, int words) {}

    record Block(String tag, String text) {}

    static List<Block> blocks(Element root) {
        List<Block> blocks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        walk(root, PARAGRAPH, current, blocks);
        flush(PARAGRAPH, current, blocks);
        return blocks;
    }

    private static void walk(Element element, String blockTag, StringBuilder current, List<Block> blocks) {
        for (Node child : element.childNodes()) {
            if (child instanceof TextNode text) {
                current.append(text.getWholeText());
            } else if (child instanceof Element nested && !UNREAD.contains(nested.normalName())) {
                String tag = nested.normalName();
                if (tag.equals("br")) {
                    current.append(' ');
                } else if (BLOCKS.contains(tag)) {
                    flush(blockTag, current, blocks);
                    walk(nested, tag, current, blocks);
                    flush(tag, current, blocks);
                } else {
                    walk(nested, blockTag, current, blocks);
                }
            }
        }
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
        Subject main =
                subjects.stream().filter(Common::isMainResource).findFirst().orElse(null);
        if (main == null) {
            return List.of();
        }
        String language = Common.languageOf(main.language());
        List<String> texts = new ArrayList<>();
        List<Sentence> sentences = new ArrayList<>();
        int paragraphs = 0;
        int paragraphWords = 0;
        int h2 = 0;
        int lineWords = 0;
        for (Subject subject : subjects) {
            for (String property : fields.singleLine(subject)) {
                for (String value : subject.values(property)) {
                    lineWords += Text.words(value).size();
                }
            }
            List<String> richText = fields.richText(subject);
            for (String property : richText) {
                Target target = Target.property(subject.nodeUuid(), property, subject.language());
                for (String value : subject.values(property)) {
                    Element html = Jsoup.parseBodyFragment(value).body();
                    h2 += html.getElementsByTag("h2").size();
                    for (Block block : blocks(html)) {
                        texts.add(block.text());
                        int words = Text.words(block.text()).size();
                        if (block.tag().equals(PARAGRAPH)) {
                            paragraphs++;
                            paragraphWords += words;
                        }
                        Text.sentences(block.text())
                                .forEach(s -> sentences.add(new Sentence(target, s, Text.wordCount(s))));
                    }
                }
            }
            for (String property : fields.multiLine(subject)) {
                if (richText.contains(property)) {
                    continue;
                }
                Target target = Target.property(subject.nodeUuid(), property, subject.language());
                for (String value : subject.values(property)) {
                    for (String paragraph : value.split("\\R\\s*\\R")) {
                        List<String> words = Text.words(paragraph);
                        if (words.isEmpty()) {
                            continue;
                        }
                        texts.add(paragraph);
                        paragraphs++;
                        paragraphWords += words.size();
                        Text.sentences(paragraph)
                                .forEach(s -> sentences.add(new Sentence(target, s, Text.wordCount(s))));
                    }
                }
            }
        }
        String text = String.join("\n", texts);
        int words = Text.words(text).size();
        Integer score = Text.readingEase(text, language);
        Target page = new Target(main.nodeUuid(), null, main.language(), Map.of());
        List<Issue> issues = new ArrayList<>();
        long average = paragraphs == 0 ? 0 : Math.round((double) paragraphWords / paragraphs);
        // Rounded up, so that a text of more words than its sections allow is reported.
        long perSection = (words + h2) / (h2 + 1);
        for (CheckGroup group : groups) {
            if (score != null && group.reports(FLESCH, score)) {
                issues.add(new Issue(group.uuid(), FLESCH, page, Map.of(VALUE, String.valueOf(score))));
            }
            if (group.reports(LONG_PARAGRAPHS, average)) {
                issues.add(new Issue(group.uuid(), LONG_PARAGRAPHS, page, Map.of(VALUE, String.valueOf(average))));
            }
            sentences.stream()
                    .filter(s -> group.reports(LONG_SENTENCES, s.words()))
                    .limit(MAX_SENTENCE_ISSUES)
                    .forEach(s -> issues.add(new Issue(
                            group.uuid(),
                            LONG_SENTENCES,
                            s.target(),
                            Map.of(VALUE, String.valueOf(s.words()), SENTENCE, Common.clip(s.text(), MAX_SENTENCE)))));
            if (group.reports(THIN_CONTENT, words + lineWords)) {
                issues.add(
                        new Issue(group.uuid(), THIN_CONTENT, page, Map.of(VALUE, String.valueOf(words + lineWords))));
            }
            if (group.reports(HEADING_OUTLINE, perSection)) {
                issues.add(new Issue(
                        group.uuid(),
                        HEADING_OUTLINE,
                        page,
                        Map.of(
                                VALUE,
                                String.valueOf(perSection),
                                "words",
                                String.valueOf(words),
                                "headings",
                                String.valueOf(h2))));
            }
        }
        return issues;
    }
}
