package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MINOR;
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
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

class ReadabilityInspectorTest {

    private final ReadabilityInspector inspector =
            new ReadabilityInspector(fields(List.of("text"), List.of("teaser"), List.of("jcr:title")));
    private final CheckGroup group = group(
            "read",
            inspector,
            Map.of(
                    ReadabilityInspector.FLESCH,
                    new Fixed(MINOR),
                    ReadabilityInspector.LONG_PARAGRAPHS,
                    new Fixed(MINOR),
                    ReadabilityInspector.LONG_SENTENCES,
                    new Fixed(MINOR),
                    ReadabilityInspector.THIN_CONTENT,
                    new Fixed(MINOR),
                    ReadabilityInspector.HEADING_OUTLINE,
                    new Fixed(MINOR)),
            Map.of(
                    "minScore",
                    List.of("50"),
                    "maxParagraphWords",
                    List.of("80"),
                    "maxSentenceWords",
                    List.of("25"),
                    "minWords",
                    List.of("60"),
                    "maxSectionWords",
                    List.of("30")));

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
                inspector.messages().message(issue, Locale.ENGLISH));
        assertEquals(
                "Une phrase compte 40 mots, plus de 25 : « Sharing truthful and well … protecting our natural"
                        + " resources. »",
                inspector.messages().message(issue, Locale.FRENCH));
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
        assertEquals(Map.of("average", "90", "max", "80"), issue.data());
        assertEquals("page", issue.target().nodeUuid());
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
