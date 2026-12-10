package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Severity;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.jahia.community.contentgovernance.inspectors.Fixtures.foreignIssue;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.rule;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AxeInspectorTest {

    private final AxeInspector inspector = new AxeInspector();
    private final Rule rule = rule("axe", new AxeInspector(), Map.of("imageAlt", Severity.MAJOR), Map.of());

    @Test
    void acceptsAnElementWithItsSelector() {
        assertDoesNotThrow(() -> inspector.validate(rule, foreignIssue("axe", "imageAlt", Map.of("selector", "main > img"),
                Map.of("html", "<img src=\"a.png\">"))));
    }

    @Test
    void rejectsAnIssueWithNoSelector() {
        assertThrows(IllegalArgumentException.class,
                () -> inspector.validate(rule, foreignIssue("axe", "imageAlt", Map.of(), Map.of())));
    }

    @Test
    void rejectsUnknownDataAndOversizedValues() {
        assertThrows(IllegalArgumentException.class, () -> inspector.validate(rule,
                foreignIssue("axe", "imageAlt", Map.of("selector", "img"), Map.of("script", "x"))));
        assertThrows(IllegalArgumentException.class, () -> inspector.validate(rule,
                foreignIssue("axe", "imageAlt", Map.of("selector", "img"), Map.of("html", "x".repeat(AxeInspector.MAX_LENGTH + 1)))));
    }
}
