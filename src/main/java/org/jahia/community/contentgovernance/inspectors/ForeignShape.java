package org.jahia.community.contentgovernance.inspectors;

import org.jahia.community.contentgovernance.api.Issue;
import org.jahia.community.contentgovernance.api.Rule;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.jahia.community.contentgovernance.inspectors.Shapes.isBlank;
import static org.jahia.community.contentgovernance.inspectors.Shapes.onlyKeys;
import static org.jahia.community.contentgovernance.inspectors.Shapes.require;

/**
 * The shape of the issues of one check of a foreign rule on the rendered page: whether they point to an element,
 * the keys of their data, which of them are numbers, and their problems.
 */
record ForeignShape(boolean selector, Set<String> data, Set<String> numbers, Set<String> problems) {

    static final int MAX_LENGTH = 2000;

    /** An issue of the whole page, such as a measure. */
    static ForeignShape page(Set<String> data, Set<String> numbers) {
        return new ForeignShape(false, data, numbers, Set.of());
    }

    /** An issue of one element, which the selector names. */
    static ForeignShape element(Set<String> data, Set<String> numbers) {
        return new ForeignShape(true, data, numbers, Set.of());
    }

    ForeignShape withProblems(String... problems) {
        return new ForeignShape(selector, data, numbers, Set.of(problems));
    }

    /** Checks the issue against the shape of its check, and throws an IllegalArgumentException if it does not fit. */
    static void validate(Map<String, ForeignShape> shapes, Issue issue) {
        ForeignShape shape = shapes.get(issue.checkId());
        require(shape != null, "unknown check " + issue.checkId());
        require(!isBlank(issue.target().nodeUuid()), "no node");
        if (shape.selector()) {
            require(!isBlank(issue.target().extra().get("selector")), "no selector");
            onlyKeys(issue.target().extra(), Set.of("selector"), MAX_LENGTH, "target");
        } else {
            require(issue.target().extra().isEmpty(), "an issue of the page has no locator");
        }
        Set<String> allowed = new HashSet<>(shape.data());
        if (!shape.problems().isEmpty()) {
            allowed.add(Common.PROBLEM);
            String problem = issue.data().get(Common.PROBLEM);
            require(problem != null && shape.problems().contains(problem), "unknown problem");
        }
        onlyKeys(issue.data(), allowed, MAX_LENGTH, "data");
        for (String number : shape.numbers()) {
            if (issue.data().containsKey(number)) {
                number(issue.data().get(number), number);
            }
        }
    }

    static long number(String value, String name) {
        try {
            long number = Long.parseLong(value);
            require(number >= 0, name + " is negative");
            return number;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " is not a number");
        }
    }

    /** Checks that a measure of the issue is over the limit that the rule sets. */
    static void over(Rule rule, Issue issue, String measure, String setting, long fallback) {
        long value = number(issue.data().get(measure), measure);
        require(value > Common.setting(rule, setting, fallback), measure + " is not over " + setting);
    }

    /** Checks that a measure of the issue is under the limit that the rule sets. */
    static void under(Rule rule, Issue issue, String measure, String setting, long fallback) {
        long value = number(issue.data().get(measure), measure);
        require(value < Common.setting(rule, setting, fallback), measure + " is not under " + setting);
    }
}
