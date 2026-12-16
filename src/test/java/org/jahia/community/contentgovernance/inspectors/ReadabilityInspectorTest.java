package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Direction.MAX;
import static org.jahia.community.contentgovernance.api.Direction.MIN;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jahia.community.contentgovernance.api.Check.Graded;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.RenderedPage;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Subject;
import org.jahia.community.contentgovernance.api.Target;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

class ReadabilityInspectorTest {

    private static final String TEN_WORDS = "One two three four five six seven eight nine ten. ";

    private final ReadabilityInspector inspector = new ReadabilityInspector();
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
                    new Graded(MIN, 60L, 20L),
                    ReadabilityInspector.HEADING_OUTLINE,
                    new Graded(MAX, 30L, null)),
            Map.of());

    private record Page(String language, RenderedPage renderedPage) implements Subject {
        @Override
        public String nodeUuid() {
            return "page";
        }

        @Override
        public boolean isNodeType(String type) {
            return "jnt:page".equals(type);
        }

        @Override
        public List<String> values(String name) {
            return List.of();
        }
    }

    private static Subject page(String body) {
        return new Page("en", RenderedPage.rendered("<!DOCTYPE html><html><body>" + body + "</body></html>"));
    }

    private List<Issue> inspect(String body) {
        return inspector.inspect(List.of(group), List.of(page(body)));
    }

    private List<String> found(String body) {
        return inspect(body).stream().map(Issue::checkId).toList();
    }

    private Issue issue(String body, String checkId) {
        return inspect(body).stream()
                .filter(i -> i.checkId().equals(checkId))
                .findFirst()
                .orElseThrow();
    }

    private static int words(String html) {
        return ReadabilityInspector.measure(ReadabilityInspector.scope(Jsoup.parse(html)), "en")
                .words();
    }

    @Test
    void aPageWithAMainElementIsReadInItsMainElementOnly() {
        String chrome =
                "<header><p>Site header words here</p></header><nav><ul><li>Home</li><li>About us</li></ul></nav>";
        String main = "<main><header><h1>Article title</h1></header><p>" + TEN_WORDS + "</p></main>";
        assertEquals(12, words(chrome + main + "<footer>Footer words</footer>"));
        assertEquals(
                12, words(chrome + main.replace("<main>", "<div role=\"main\">").replace("</main>", "</div>")));
    }

    @Test
    void aPageWithoutAMainElementLeavesItsChromeOut() {
        String body = "<header>Header</header><nav>Menu</nav><div role=\"navigation\">Home About</div>"
                + "<div role=\"banner\">Banner</div><div role=\"contentinfo\">Legal</div>"
                + "<div role=\"complementary\">Related</div><div role=\"search\">Search</div><aside>Aside</aside>"
                + "<p>" + TEN_WORDS + "</p><footer>Footer</footer>";
        assertEquals(10, words(body));
    }

    @Test
    void elementsThatHoldNoTextAreLeftOut() {
        String body = "<main><p>" + TEN_WORDS + "</p><script>var words = 'one two';</script><style>p{}</style>"
                + "<noscript>Enable scripts</noscript><template><p>Later</p></template><svg><text>Logo</text></svg>"
                + "<button>Read more</button><select><option>French</option></select><textarea>Draft</textarea>"
                + "</main>";
        assertEquals(10, words(body));
    }

    @Test
    void theH2HeadingsOfTheChromeAreNotCounted() {
        String text = "<p>" + TEN_WORDS.repeat(6) + "</p>";
        Issue outline = issue(
                "<aside><h2>Related</h2></aside>" + text + "<footer><h2>Contact</h2></footer>",
                ReadabilityInspector.HEADING_OUTLINE);
        assertEquals("0", outline.data().get("headings"));
        assertEquals("60", outline.data().get("words"));
    }

    @Test
    void splitsTheTextIntoBlocks() {
        assertEquals(
                List.of(
                        new ReadabilityInspector.Block("p", "Intro"),
                        new ReadabilityInspector.Block("h2", "Title"),
                        new ReadabilityInspector.Block("p", "Café au lait."),
                        new ReadabilityInspector.Block("li", "Item")),
                ReadabilityInspector.blocks(ReadabilityInspector.scope(Jsoup.parse(
                        "<main>Intro<h2>Title</h2><p>Caf&eacute; au<br>lait.<!-- note --><script>var a = '<p>';"
                                + "</script></p><ul><li>Item</ul></main>"))));
    }

    @Test
    void measuresTheTextOfTheRenderedPage() {
        String sentence = "Notwithstanding considerable organizational complexity, interdepartmental coordination "
                + "necessitates comprehensive documentation, systematic prioritization, rigorous verification, "
                + "continuous communication, and institutional accountability across every operational dimension "
                + "of the entire enterprise. ";
        assertEquals(
                List.of("flesch", "longSentences", "longSentences", "thinContent", "headingOutline"),
                found("<main><p>" + sentence.repeat(2) + "</p></main>"));
    }

    @Test
    void everyIssueTargetsTheMainResource() {
        List<Issue> issues = inspect("<p>" + TEN_WORDS.repeat(5) + "</p><p>A sentence that goes on and on and on and"
                + " on and on and on and on and on and on and on and on and on and on.</p>");
        assertTrue(issues.size() >= 2);
        assertTrue(issues.stream().allMatch(i -> i.target().equals(new Target("page", null, "en", Map.of()))));
    }

    @Test
    void quotesALongSentenceByItsEndsAndKeepsItWholeInTheData() {
        String sentence = "Sharing truthful and well researched media about the state of the world, its oceans, its"
                + " forests and the people who live in it is one of the many ways in which we can all help in"
                + " protecting our natural resources.";
        Issue issue = issue("<main><p>" + sentence + "</p></main>", ReadabilityInspector.LONG_SENTENCES);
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
        assertTrue(found("<main>" + section.repeat(3) + "</main>").isEmpty());
    }

    @Test
    void reportsTheAverageLengthOfTheParagraphsOnly() {
        String body = "<main><p>" + TEN_WORDS.repeat(9) + "</p><ul><li>Short item</li></ul></main>";
        assertEquals(
                Map.of("value", "90"),
                issue(body, ReadabilityInspector.LONG_PARAGRAPHS).data());
    }

    @Test
    void reportsTheWordsPerSectionRoundedUp() {
        Issue issue = issue(
                "<main><p>" + TEN_WORDS.repeat(6) + "</p><h2>Part</h2></main>", ReadabilityInspector.HEADING_OUTLINE);
        assertEquals(Map.of("value", "31", "words", "61", "headings", "1"), issue.data());
        assertEquals(
                "The text has 61 words and 1 h2 heading: 31 words per section, more than 30.",
                group.message(issue, Locale.ENGLISH));
        assertEquals(
                "Le texte compte 61 mots et 1 titre h2 : 31 mots par section, plus de 30.",
                group.message(issue, Locale.FRENCH));
    }

    @Test
    void aShortTextIsMinorAndAVeryShortOneMajor() {
        Issue minor = issue("<main><p>" + TEN_WORDS.repeat(3) + "</p></main>", ReadabilityInspector.THIN_CONTENT);
        Issue major = issue("<main><p>" + TEN_WORDS + "</p></main>", ReadabilityInspector.THIN_CONTENT);

        assertEquals(Severity.MINOR, group.severity(ReadabilityInspector.THIN_CONTENT, minor.data()));
        assertEquals("The page has 30 words, fewer than 60.", group.message(minor, Locale.ENGLISH));
        assertEquals(Severity.MAJOR, group.severity(ReadabilityInspector.THIN_CONTENT, major.data()));
        assertEquals("La page compte 10 mots, moins de 20.", group.message(major, Locale.FRENCH));
    }

    @Test
    void theFormulaFollowsTheLanguageOfTheAudit() {
        String body = "<!DOCTYPE html><html><body><main><p>"
                + "The committee reviewed the proposal and approved the budget for next year. ".repeat(4)
                + "</p></main></body></html>";
        CheckGroup any =
                group("any", inspector, Map.of(ReadabilityInspector.FLESCH, new Graded(MIN, null, 101L)), Map.of());
        String english = inspector
                .inspect(List.of(any), List.of(new Page("en", RenderedPage.rendered(body))))
                .get(0)
                .data()
                .get("value");
        String french = inspector
                .inspect(List.of(any), List.of(new Page("fr_FR", RenderedPage.rendered(body))))
                .get(0)
                .data()
                .get("value");
        assertNotEquals(english, french);
    }

    @Test
    void scoresOnlyALongEnoughTextInALanguageWithAFormula() {
        String text = "The cat sat on the mat. ".repeat(10);
        assertNull(Text.readingEase("Too short.", "en"));
        assertNull(Text.readingEase(text, "ja"));
        assertTrue(Text.readingEase(text, "en") > 90);
        assertTrue(Text.readingEase(text, "fr") > 0);
    }

    @Test
    void aPageThatDidNotRenderFailsTheGroup() {
        assertThrows(
                IllegalStateException.class,
                () -> inspector.inspect(List.of(group), List.of(new Page("en", RenderedPage.failed("redirect")))));
    }
}
