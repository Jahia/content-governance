package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.api.Severity.MAJOR;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.rule;
import static org.jahia.community.contentgovernance.inspectors.Fixtures.subject;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.Check.Fixed;
import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Rule;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

class RegexpInspectorTest {

    private final RegexpInspector inspector = new RegexpInspector();

    private static Rule forbidden(List<String> nodeTypes) {
        return rule(
                "r1",
                new RegexpInspector(),
                Map.of(RegexpInspector.MATCH, new Fixed(MAJOR)),
                Map.of(
                        "nodeTypes",
                        nodeTypes,
                        "properties",
                        List.of("text"),
                        "pattern",
                        List.of("(?i)click here"),
                        RegexpInspector.MUST_MATCH,
                        List.of("false")));
    }

    private static Rule required() {
        return rule(
                "r2",
                new RegexpInspector(),
                Map.of(RegexpInspector.MATCH, new Fixed(MAJOR)),
                Map.of(
                        "properties",
                        List.of("text"),
                        "pattern",
                        List.of("(?i)contact us"),
                        RegexpInspector.MUST_MATCH,
                        List.of("true")));
    }

    @Test
    void reportsEachMatchWithItsPosition() {
        Subject text =
                subject("n1", Set.of("jnt:text", "jnt:content"), Map.of("text", List.of("Click here, or click HERE.")));

        List<Issue> issues = inspector.inspect(List.of(forbidden(List.of("jnt:content"))), List.of(text));

        assertEquals(2, issues.size());
        assertEquals("n1", issues.get(0).target().nodeUuid());
        assertEquals("text", issues.get(0).target().property());
        assertEquals("en", issues.get(0).target().language());
        assertEquals(
                Map.of("match", "click HERE", "start", "15", "end", "25"),
                issues.get(1).data());
    }

    @Test
    void skipsNodesOfOtherTypes() {
        Subject title = subject("n1", Set.of("jnt:title"), Map.of("text", List.of("click here")));

        assertTrue(inspector
                .inspect(List.of(forbidden(List.of("jnt:text"))), List.of(title))
                .isEmpty());
    }

    @Test
    void runsOnEveryTypeWhenTheRuleListsNone() {
        Subject title = subject("n1", Set.of("jnt:title"), Map.of("text", List.of("click here")));

        assertEquals(
                1,
                inspector.inspect(List.of(forbidden(List.of())), List.of(title)).size());
    }

    @Test
    void skipsARuleWithAnInvalidPatternAndRunsTheOthers() {
        Rule broken = rule(
                "broken",
                new RegexpInspector(),
                Map.of(RegexpInspector.MATCH, new Fixed(MAJOR)),
                Map.of("properties", List.of("text"), "pattern", List.of("(")));
        Subject text = subject("n1", Set.of("jnt:text"), Map.of("text", List.of("click here")));

        List<Issue> issues = inspector.inspect(List.of(broken, forbidden(List.of())), List.of(text));

        assertEquals(List.of("r1"), issues.stream().map(Issue::ruleUuid).toList());
    }

    @Test
    void reportsOnceAValueThatDoesNotMatchWhenTheRuleMustMatch() {
        Subject text =
                subject("n1", Set.of("jnt:text"), Map.of("text", List.of("Read our offer.", "Contact us today")));

        List<Issue> issues = inspector.inspect(List.of(required()), List.of(text));

        assertEquals(1, issues.size());
        assertEquals("text", issues.get(0).target().property());
        assertEquals(
                Map.of(RegexpInspector.PROBLEM, RegexpInspector.MISSING),
                issues.get(0).data());
    }

    @Test
    void reportsNothingForAMissingValueWhenTheRuleMustMatch() {
        Subject title = subject("n1", Set.of("jnt:text"), Map.of("jcr:title", List.of("No text")));

        assertTrue(inspector.inspect(List.of(required()), List.of(title)).isEmpty());
    }

    @Test
    void readsAMissingMustMatchAsMustNotMatch() {
        Subject text = subject("n1", Set.of("jnt:text"), Map.of("text", List.of("click here")));

        assertEquals(
                1,
                inspector.inspect(List.of(forbidden(List.of())), List.of(text)).size());
    }

    @Test
    void runsABacktrackingPatternInLinearTime() {
        Rule rule = rule(
                "slow",
                new RegexpInspector(),
                Map.of(RegexpInspector.MATCH, new Fixed(MAJOR)),
                Map.of(
                        "properties",
                        List.of("text"),
                        "pattern",
                        List.of("(.*a){31}"),
                        RegexpInspector.MUST_MATCH,
                        List.of("false")));
        Subject text = subject("n1", Set.of("jnt:text"), Map.of("text", List.of("a".repeat(30) + "!")));

        long start = System.nanoTime();
        assertTrue(inspector.inspect(List.of(rule), List.of(text)).isEmpty());
        assertTrue(System.nanoTime() - start < 2_000_000_000L, "took more than 2 s");
    }
}
