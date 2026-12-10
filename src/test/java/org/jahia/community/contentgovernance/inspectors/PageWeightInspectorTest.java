package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Severity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.jahia.community.contentgovernance.inspectors.Fixtures.foreignIssue;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.rule;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PageWeightInspectorTest {

    private final PageWeightInspector inspector = new PageWeightInspector();
    private final Rule rule = rule("weight", new PageWeightInspector(),
            Map.of(PageWeightInspector.TOO_HEAVY, Severity.MINOR), Map.of("maxBytes", List.of("1000")));

    @Test
    void acceptsAPageOverTheLimit() {
        assertDoesNotThrow(() -> inspector.validate(rule,
                foreignIssue("weight", PageWeightInspector.TOO_HEAVY, Map.of(), Map.of("totalBytes", "1001", "requests", "12"))));
    }

    @Test
    void rejectsAPageUnderTheLimit() {
        assertThrows(IllegalArgumentException.class,
                () -> inspector.validate(rule, foreignIssue("weight", PageWeightInspector.TOO_HEAVY, Map.of(), Map.of("totalBytes", "1000"))));
    }

    @Test
    void rejectsAMeasureThatIsNoNumberOrIsMissing() {
        assertThrows(IllegalArgumentException.class,
                () -> inspector.validate(rule, foreignIssue("weight", PageWeightInspector.TOO_HEAVY, Map.of(), Map.of("totalBytes", "big"))));
        assertThrows(IllegalArgumentException.class,
                () -> inspector.validate(rule, foreignIssue("weight", PageWeightInspector.TOO_HEAVY, Map.of(), Map.of())));
    }

    @Test
    void rejectsALocator() {
        assertThrows(IllegalArgumentException.class, () -> inspector.validate(rule,
                foreignIssue("weight", PageWeightInspector.TOO_HEAVY, Map.of("selector", "img"), Map.of("totalBytes", "5000"))));
    }
}
