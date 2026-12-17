package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.foreignIssue;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.group;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.junit.jupiter.api.Test;

class AxeInspectorTest {

    private final AxeInspector inspector = new AxeInspector();
    private final CheckGroup group = group("axe", new AxeInspector(), Map.of("image-alt", new Fixed(MAJOR)), Map.of());

    @Test
    void acceptsAnElementWithItsSelector() {
        assertDoesNotThrow(() -> inspector.validate(
                group,
                foreignIssue(
                        "axe", "image-alt", Map.of("selector", "main > img"), Map.of("html", "<img src=\"a.png\">"))));
    }

    @Test
    void acceptsTheSelectorOfTheElementInTheEditFrame() {
        assertDoesNotThrow(() -> inspector.validate(
                group,
                foreignIssue(
                        "axe",
                        "image-alt",
                        Map.of("selector", "main > img", "editFrameSelector", "body > div > div:nth-of-type(3) > img"),
                        Map.of("html", "<img src=\"a.png\">"))));
    }

    @Test
    void rejectsAnIssueWithNoSelector() {
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(group, foreignIssue("axe", "image-alt", Map.of(), Map.of())));
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(
                        group, foreignIssue("axe", "image-alt", Map.of("editFrameSelector", "body > img"), Map.of())));
    }

    @Test
    void rejectsAnOversizedOrUnknownLocator() {
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(
                        group,
                        foreignIssue(
                                "axe",
                                "image-alt",
                                Map.of("selector", "img", "editFrameSelector", "i".repeat(AxeInspector.MAX_LENGTH + 1)),
                                Map.of())));
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(
                        group,
                        foreignIssue("axe", "image-alt", Map.of("selector", "img", "xpath", "//img"), Map.of())));
    }

    @Test
    void rejectsUnknownDataAndOversizedValues() {
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(
                        group, foreignIssue("axe", "image-alt", Map.of("selector", "img"), Map.of("script", "x"))));
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(
                        group,
                        foreignIssue(
                                "axe",
                                "image-alt",
                                Map.of("selector", "img"),
                                Map.of("html", "x".repeat(AxeInspector.MAX_LENGTH + 1)))));
    }

    @Test
    void acceptsThePreviousHeadingOfAHeadingOrderIssue() {
        assertDoesNotThrow(() -> inspector.validate(
                group,
                foreignIssue(
                        "axe",
                        "heading-order",
                        Map.of("selector", "h3"),
                        Map.of(
                                "html",
                                "<h3 class=\"lead\">Digitall is a global…",
                                "previous",
                                "<h1>We are a global…"))));
    }

    @Test
    void rejectsAPreviousElementOnAnotherCheckOrOversized() {
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(
                        group,
                        foreignIssue(
                                "axe",
                                "image-alt",
                                Map.of("selector", "img"),
                                Map.of("html", "<img>", "previous", "<h1>"))));
        assertThrows(
                IllegalArgumentException.class,
                () -> inspector.validate(
                        group,
                        foreignIssue(
                                "axe",
                                "heading-order",
                                Map.of("selector", "h3"),
                                Map.of("html", "<h3>", "previous", "h".repeat(AxeInspector.MAX_LENGTH + 1)))));
    }
}
