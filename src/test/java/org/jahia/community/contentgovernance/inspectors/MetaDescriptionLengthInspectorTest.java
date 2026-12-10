package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Severity;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.jahia.community.contentgovernance.inspectors.Fixtures.rule;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetaDescriptionLengthInspectorTest {

    private final Rule rule = rule("length", new MetaDescriptionLengthInspector(),
            Map.of(MetaDescriptionLengthInspector.TOO_SHORT, Severity.MAJOR, MetaDescriptionLengthInspector.TOO_LONG,
                    Severity.MINOR),
            Map.of("min", List.of("10"), "max", List.of("20")));

    private static Subject page(String id, String description) {
        return subject(id, Set.of("jnt:page"),
                description == null ? Map.of() : Map.of("jcr:description", List.of(description)));
    }

    @Test
    void runsBothChecksOnEveryPageInOneCall() {
        List<Issue> issues = new MetaDescriptionLengthInspector().inspect(List.of(rule), List.of(
                page("short", "Too short"),
                page("long", "Much longer than twenty characters"),
                page("missing", null),
                page("fine", "Fifteen chars..")));

        assertEquals(List.of("short:tooShort", "long:tooLong", "missing:tooShort"),
                issues.stream().map(i -> i.target().nodeUuid() + ":" + i.checkId()).toList());
        assertEquals("jcr:description", issues.get(0).target().property());
        assertEquals(Map.of("length", "9", "min", "10"), issues.get(0).data());
    }

    @Test
    void skipsANodeThatIsNoPageOrMainResource() {
        Subject text = subject("text", Set.of("jnt:text"), Map.of());
        assertTrue(new MetaDescriptionLengthInspector().inspect(List.of(rule), List.of(text)).isEmpty());
    }

    @Test
    void skipsADisabledCheck() {
        Rule onlyTooLong = rule("long-only", new MetaDescriptionLengthInspector(),
                Map.of(MetaDescriptionLengthInspector.TOO_LONG, Severity.MINOR),
                Map.of("min", List.of("10"), "max", List.of("20")));
        assertTrue(new MetaDescriptionLengthInspector().inspect(List.of(onlyTooLong), List.of(page("short", "Short")))
                .isEmpty());
    }
}
