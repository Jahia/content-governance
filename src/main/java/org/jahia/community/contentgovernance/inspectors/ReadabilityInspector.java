package org.jahia.community.contentgovernance.inspectors;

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
                    Html.Element html = Html.parse(value);
                    h2 += html.find("h2").size();
                    for (Html.Block block : Html.blocks(html)) {
                        texts.add(block.text());
                        int words = Text.words(block.text()).size();
                        if (block.tag().equals("p")) {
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
        for (CheckGroup group : groups) {
            long minScore = Common.setting(group, "minScore");
            if (group.isEnabled(FLESCH) && score != null && score < minScore) {
                issues.add(new Issue(
                        group.uuid(),
                        FLESCH,
                        page,
                        Map.of("score", String.valueOf(score), "min", String.valueOf(minScore))));
            }
            long maxParagraph = Common.setting(group, "maxParagraphWords");
            long average = paragraphs == 0 ? 0 : Math.round((double) paragraphWords / paragraphs);
            if (group.isEnabled(LONG_PARAGRAPHS) && average > maxParagraph) {
                issues.add(new Issue(
                        group.uuid(),
                        LONG_PARAGRAPHS,
                        page,
                        Map.of("average", String.valueOf(average), "max", String.valueOf(maxParagraph))));
            }
            long maxSentence = Common.setting(group, "maxSentenceWords");
            if (group.isEnabled(LONG_SENTENCES)) {
                sentences.stream()
                        .filter(s -> s.words() > maxSentence)
                        .limit(MAX_SENTENCE_ISSUES)
                        .forEach(s -> issues.add(new Issue(
                                group.uuid(),
                                LONG_SENTENCES,
                                s.target(),
                                Map.of(
                                        "words",
                                        String.valueOf(s.words()),
                                        "max",
                                        String.valueOf(maxSentence),
                                        SENTENCE,
                                        Common.clip(s.text(), MAX_SENTENCE)))));
            }
            long minWords = Common.setting(group, "minWords");
            if (group.isEnabled(THIN_CONTENT) && words + lineWords < minWords) {
                issues.add(new Issue(
                        group.uuid(),
                        THIN_CONTENT,
                        page,
                        Map.of("words", String.valueOf(words + lineWords), "min", String.valueOf(minWords))));
            }
            long maxSection = Common.setting(group, "maxSectionWords");
            if (group.isEnabled(HEADING_OUTLINE) && words > maxSection * (h2 + 1)) {
                issues.add(new Issue(
                        group.uuid(),
                        HEADING_OUTLINE,
                        page,
                        Map.of(
                                "words",
                                String.valueOf(words),
                                "headings",
                                String.valueOf(h2),
                                "max",
                                String.valueOf(maxSection))));
            }
        }
        return issues;
    }
}
