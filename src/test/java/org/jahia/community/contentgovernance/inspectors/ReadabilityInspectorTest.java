package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Direction.MAX;
import static org.jahia.community.contentgovernance.api.Direction.MIN;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.fields;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Subject;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

class ReadabilityInspectorTest {

    private final ReadabilityInspector inspector =
            new ReadabilityInspector(fields(List.of("text"), List.of("teaser"), List.of("jcr:title")));
    private final CheckGroup group = group(
            "read",
            inspector,
            Map.of(
                    ReadabilityInspector.FLESCH,
                    new Graded(MIN, null, 50L),
                    ReadabilityInspector.LONG_PARAGRAPHS,
                    new Graded(MAX, 80L, null),
                    ReadabilityInspector.LONG_SENTENCES,
                    new Graded(MAX, 25L, null),
                    ReadabilityInspector.THIN_CONTENT,
                    new Graded(MIN, 60L, null),
                    ReadabilityInspector.HEADING_OUTLINE,
                    new Graded(MAX, 30L, null)),
            Map.of());

    private static final Subject PAGE = subject("page", Set.of("jnt:page"), Map.of());

    private static Subject text(String id, String html) {
        return subject(id, Set.of("jnt:bigText"), Map.of("text", List.of(html)));
    }

    private List<String> found(Subject... subjects) {
        return inspector.inspect(List.of(group), List.of(subjects)).stream()
                .map(i -> i.target().nodeUuid() + ":" + i.checkId())
                .toList();
    }

    @Test
    void measuresTheTextOfTheMainResourceAndItsContent() {
        String sentence = "Notwithstanding considerable organizational complexity, interdepartmental coordination "
                + "necessitates comprehensive documentation, systematic prioritization, rigorous verification, "
                + "continuous communication, and institutional accountability across every operational dimension "
                + "of the entire enterprise. ";
        assertEquals(
                List.of(
                        "page:flesch",
                        "text:longSentences",
                        "text:longSentences",
                        "page:thinContent",
                        "page:headingOutline"),
                found(PAGE, text("text", "<p>" + sentence.repeat(2) + "</p>")));
    }

    @Test
    void quotesALongSentenceByItsEndsAndKeepsItWholeInTheData() {
        String sentence = "Sharing truthful and well researched media about the state of the world, its oceans, its"
                + " forests and the people who live in it is one of the many ways in which we can all help in"
                + " protecting our natural resources.";
        Issue issue = inspector.inspect(List.of(group), List.of(PAGE, text("text", "<p>" + sentence + "</p>"))).stream()
                .filter(i -> i.checkId().equals(ReadabilityInspector.LONG_SENTENCES))
                .findFirst()
                .orElseThrow();
        assertEquals(sentence, issue.data().get("sentence"));
        assertEquals(
                "A sentence has 40 words, more than 25: \"Sharing truthful and well … protecting our natural"
                        + " resources.\"",
                group.message(issue, Locale.ENGLISH));
        assertEquals(
                "Une phrase compte 40 mots, plus de 25 : « Sharing truthful and well … protecting our natural"
                        + " resources. »",
                group.message(issue, Locale.FRENCH));
    }

    @Test
    void splitsARichTextIntoBlocks() {
        assertEquals(
                List.of(
                        new ReadabilityInspector.Block("p", "Intro"),
                        new ReadabilityInspector.Block("h2", "Title"),
                        new ReadabilityInspector.Block("p", "Café au lait."),
                        new ReadabilityInspector.Block("li", "Item")),
                ReadabilityInspector.blocks(Jsoup.parseBodyFragment(
                                "Intro<h2>Title</h2><p>Caf&eacute; au<br>lait.<!-- note --><script>var a = '<p>';"
                                        + "</script></p><ul><li>Item</ul>")
                        .body()));
    }

    @Test
    void quotesASentenceOfTenWordsWhole() {
        assertEquals(
                "One two three four five six seven eight nine ten.",
                Text.byItsEnds("One two three four five six seven eight nine ten.", 10, 4));
        assertEquals(
                "One two three four … eight nine ten eleven.",
                Text.byItsEnds(" One two three four five six seven eight nine ten eleven.", 10, 4));
    }

    @Test
    void passesShortSentencesInSectionsOfALongEnoughText() {
        String section = "<h2>Part</h2><p>" + "We write short words. ".repeat(6) + "</p>";
        assertTrue(found(PAGE, text("text", section.repeat(3))).isEmpty());
    }

    @Test
    void reportsTheAverageLengthOfTheParagraphs() {
        String paragraph = "<p>" + "One two three four five six seven eight nine ten. ".repeat(9) + "</p>";
        Issue issue = inspector.inspect(List.of(group), List.of(PAGE, text("text", paragraph))).stream()
                .filter(i -> i.checkId().equals(ReadabilityInspector.LONG_PARAGRAPHS))
                .findFirst()
                .orElseThrow();
        assertEquals(Map.of("value", "90"), issue.data());
        assertEquals("page", issue.target().nodeUuid());
    }

    @Test
    void reportsTheWordsPerSectionRoundedUp() {
        String text = "<p>" + "One two three four five six seven eight nine ten. ".repeat(6) + "</p><h2>Part</h2>";
        Issue issue = inspector.inspect(List.of(group), List.of(PAGE, text("text", text))).stream()
                .filter(i -> i.checkId().equals(ReadabilityInspector.HEADING_OUTLINE))
                .findFirst()
                .orElseThrow();
        assertEquals(Map.of("value", "31", "words", "61", "headings", "1"), issue.data());
        assertEquals(
                "The text has 61 words and 1 h2 headings: 31 words per section, more than 30.",
                group.message(issue, Locale.ENGLISH));
    }

    @Test
    void reportsAValuePastTheStricterThresholdOfAGroup() {
        Subject teaser =
                subject("teaser", Set.of("jnt:news"), Map.of("teaser", List.of("We write short words. ".repeat(20))));
        CheckGroup strict = group(
                "strict", inspector, Map.of(ReadabilityInspector.THIN_CONTENT, new Graded(MIN, 60L, 100L)), Map.of());
        CheckGroup lenient = group(
                "lenient", inspector, Map.of(ReadabilityInspector.THIN_CONTENT, new Graded(MIN, 60L, null)), Map.of());

        List<Issue> issues = inspector.inspect(List.of(strict, lenient), List.of(PAGE, teaser));

        assertEquals(1, issues.size());
        assertEquals(Map.of("value", "80"), issues.get(0).data());
        assertEquals(
                Severity.MAJOR,
                strict.severity(ReadabilityInspector.THIN_CONTENT, issues.get(0).data()));
    }

    @Test
    void readsTextOnSeveralLinesAsParagraphs() {
        Subject teaser = subject("teaser", Set.of("jnt:news"), Map.of("teaser", List.of("Short one.\n\nAnother.")));
        assertEquals(List.of("page:thinContent"), found(PAGE, teaser));
    }

    @Test
    void countsTheTitlesInTheWordsOfThePage() {
        Subject headline = subject(
                "headline",
                Set.of("jnt:text"),
                Map.of("jcr:title", List.of("One two three four five six seven eight nine ten")));
        Subject teaser =
                subject("teaser", Set.of("jnt:news"), Map.of("teaser", List.of("We write short words. ".repeat(13))));
        assertTrue(found(PAGE, teaser).contains("page:thinContent"));
        assertTrue(!found(PAGE, teaser, headline).contains("page:thinContent"));
    }

    @Test
    void doesNotRunWithoutAMainResource() {
        assertTrue(found(text("text", "<p>Alone.</p>")).isEmpty());
    }

    @Test
    void scoresOnlyALongEnoughTextInALanguageWithAFormula() {
        String text = "The cat sat on the mat. ".repeat(10);
        assertNull(Text.readingEase("Too short.", "en"));
        assertNull(Text.readingEase(text, "ja"));
        assertTrue(Text.readingEase(text, "en") > 90);
        assertTrue(Text.readingEase(text, "fr") > 0);
    }
}
