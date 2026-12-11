package org.jahia.community.contentgovernance.inspectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jahia.community.contentgovernance.api.Inspector;
import org.junit.jupiter.api.Test;

class RuleTypesTest {

    private static final Pattern TYPE = Pattern.compile("^\\[(contentgovernance:\\w+)] > contentgovernance:rule$");
    private static final Pattern CHECK = Pattern.compile(
            "^ - (\\w+) \\(string, choicelist\\[contentGovernanceSeverity]\\) = '(major|minor|disabled)' autocreated$");

    @Test
    void theNodeTypeOfEachInspectorDeclaresEachCheckWithADefault() throws IOException {
        Map<String, List<String>> checks = checksOfTypes();
        for (Inspector inspector : MessagesTest.INSPECTORS) {
            List<String> declared = checks.get(inspector.ruleNodeType());
            assertTrue(declared != null, inspector.ruleNodeType() + " is not in definitions.cnd");
            assertEquals(inspector.checkIds(), declared, inspector.ruleNodeType());
        }
    }

    @Test
    void eachNumberOrFlagOfARuleTypeHasADefault() throws IOException {
        Pattern setting = Pattern.compile("^ - (\\w+) \\((long|boolean)\\).*");
        Pattern withDefault = Pattern.compile("^ - \\w+ \\((long|boolean)\\) = [\\w.-]+ autocreated$");
        for (String line : Files.readAllLines(Path.of("src/main/resources/META-INF/definitions.cnd"))) {
            if (setting.matcher(line).matches()) {
                assertTrue(withDefault.matcher(line).matches(), line);
            }
        }
    }

    @Test
    void noCheckTakesTheNameOfAPropertyOfEveryRule() {
        for (Inspector inspector : MessagesTest.INSPECTORS) {
            assertTrue(
                    !inspector.checkIds().contains("excludedSites"),
                    inspector.ruleNodeType() + " has a check excludedSites");
        }
    }

    @Test
    void onlyTheRegexpInspectorLabelsItsChecksWithTheTitleOfTheRule() {
        for (Inspector inspector : MessagesTest.INSPECTORS) {
            assertEquals(
                    inspector instanceof RegexpInspector,
                    inspector.labelsChecksWithRuleTitle(),
                    inspector.ruleNodeType());
        }
    }

    @Test
    void theAxeRuleTypeShipsTheCatalogueOfTheRuleList() throws IOException {
        Map<String, String> defaults = new HashMap<>();
        String type = null;
        for (String line : Files.readAllLines(Path.of("src/main/resources/META-INF/definitions.cnd"))) {
            Matcher start = TYPE.matcher(line);
            Matcher check = CHECK.matcher(line);
            if (start.matches()) {
                type = start.group(1);
            } else if (check.matches() && AxeInspector.RULE_NODE_TYPE.equals(type)) {
                defaults.put(check.group(1), check.group(2));
            }
        }
        assertEquals(96, AxeInspector.CHECKS.size());
        assertEquals(
                49,
                defaults.values().stream()
                        .filter(severity -> !severity.equals("disabled"))
                        .count());
        assertEquals("major", defaults.get("imageAlt"));
        assertEquals("minor", defaults.get("serverSideImageMap"));
        assertEquals("disabled", defaults.get("hiddenContent"));
    }

    @Test
    void theBundleOfTheRuleTypesIsAscii() throws IOException {
        // JahiaPropertyResourceBundle reads ISO-8859-1: a UTF-8 letter shows as two.
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/resources"))) {
            for (Path file : files.toList()) {
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    assertTrue(lines.get(i).chars().allMatch(c -> c < 128), file.getFileName() + ":" + (i + 1));
                }
            }
        }
    }

    private static Map<String, List<String>> checksOfTypes() throws IOException {
        Map<String, List<String>> checks = new HashMap<>();
        List<String> current = null;
        for (String line : Files.readAllLines(Path.of("src/main/resources/META-INF/definitions.cnd"))) {
            Matcher start = TYPE.matcher(line);
            Matcher check = CHECK.matcher(line);
            if (start.matches()) {
                current = new ArrayList<>();
                checks.put(start.group(1), current);
            } else if (line.startsWith("[")) {
                current = null;
            } else if (current != null && check.matches()) {
                current.add(check.group(1));
            }
        }
        return checks;
    }
}
