package org.jahia.community.contentgovernance.inspectors;

import static org.jahia.community.contentgovernance.inspectors.Shapes.LOCATOR_KEYS;
import static org.jahia.community.contentgovernance.inspectors.Shapes.isBlank;
import static org.jahia.community.contentgovernance.inspectors.Shapes.onlyKeys;
import static org.jahia.community.contentgovernance.inspectors.Shapes.require;

import java.util.Map;
import java.util.Set;
import org.jahia.community.contentgovernance.api.CheckGroup;
import org.jahia.community.contentgovernance.api.Issue;

record ForeignShape(boolean selector, Set<String> data, Set<String> numbers) {

    static final int MAX_LENGTH = 2000;

    static ForeignShape page(Set<String> data, Set<String> numbers) {
        return new ForeignShape(false, data, numbers);
    }

    static ForeignShape element(Set<String> data, Set<String> numbers) {
        return new ForeignShape(true, data, numbers);
    }

    static void validate(Map<String, ForeignShape> shapes, Issue issue) {
        ForeignShape shape = shapes.get(issue.checkId());
        require(shape != null, "unknown check " + issue.checkId());
        require(!isBlank(issue.target().nodeUuid()), "no node");
        if (shape.selector()) {
            require(!isBlank(issue.target().extra().get("selector")), "no selector");
            onlyKeys(issue.target().extra(), LOCATOR_KEYS, MAX_LENGTH, "target");
        } else {
            require(issue.target().extra().isEmpty(), "an issue of the page has no locator");
        }
        onlyKeys(issue.data(), shape.data(), MAX_LENGTH, "data");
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

    static void reported(CheckGroup group, Issue issue) {
        long value = number(issue.data().get(CheckGroup.VALUE), CheckGroup.VALUE);
        require(group.reports(issue.checkId(), value), CheckGroup.VALUE + " passes no threshold");
    }
}
