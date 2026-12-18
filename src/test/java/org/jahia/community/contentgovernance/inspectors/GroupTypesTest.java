package org.jahia.community.contentgovernance.inspectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jahia.community.contentgovernance.api.Inspector;
import org.junit.jupiter.api.Test;

class GroupTypesTest {

    private static final Pattern TYPE =
            Pattern.compile("^\\[(contentgovernance:\\w+)] > contentgovernance:(?:page|site)CheckGroup$");
    private static final Pattern CHECK = Pattern.compile(
            "^ - '?([\\w-]+)'? \\(string, choicelist\\[contentGovernanceSeverity]\\) = '(major|minor|disabled)'"
                    + " autocreated$");
    private static final Pattern THRESHOLD =
            Pattern.compile("^ - (\\w+)(Minor|Major) \\(long\\)(?: = (\\d+) autocreated)? < '\\[0,\\)'$");

    @Test
    void theNodeTypesOfEachInspectorDeclareEachOfItsChecksOnceWithADefault() throws IOException {
        Map<String, List<String>> checks = checksOfTypes();
        Map<String, Map<String, Long[]>> thresholds = thresholdsOfTypes();
        for (Inspector inspector : MessagesTest.INSPECTORS) {
            String name = inspector.getClass().getSimpleName();
            List<String> declared = new ArrayList<>();
            List<String> graded = new ArrayList<>();
            for (String type : inspector.groupNodeTypes()) {
                assertTrue(checks.containsKey(type), type + " is not in definitions.cnd");
                declared.addAll(checks.get(type));
                graded.addAll(thresholds.getOrDefault(type, Map.of()).keySet());
            }
            assertEquals(
                    inspector.checkIds().stream()
                            .filter(id -> !inspector.numericChecks().containsKey(id))
                            .sorted()
                            .toList(),
                    declared.stream().sorted().toList(),
                    name);
            assertEquals(
                    inspector.numericChecks().keySet().stream().sorted().toList(),
                    graded.stream().sorted().toList(),
                    name);
            assertTrue(
                    inspector.checkIds().containsAll(inspector.numericChecks().keySet()), name);
        }
    }

    @Test
    void theThresholdsOfTheGradedChecksDefaultToTheValuesThatJahiaShips() throws IOException {
        Map<String, Map<String, List<Long>>> shipped = Map.of(
                EcodesignInspector.GROUP_NODE_TYPE,
                Map.of(
                        "pageWeight", levels(1500L, 5000L),
                        "requests", levels(100L, 200L),
                        "thirdParty", levels(10L, 20L),
                        "domSize", levels(1500L, 2500L),
                        "heavyAssets", levels(300L, 500L),
                        "webFonts", levels(5L, 10L)),
                ReadabilityInspector.GROUP_NODE_TYPE,
                Map.of(
                        "flesch", levels(null, 50L),
                        "longParagraphs", levels(80L, null),
                        "longSentences", levels(40L, null),
                        "thinContent", levels(300L, null),
                        "headingOutline", levels(300L, null)),
                SeoInspector.GROUP_NODE_TYPE,
                Map.of(
                        "titleTooShort", levels(30L, null),
                        "titleTooLong", levels(null, 60L),
                        "descriptionTooShort", levels(null, 50L),
                        "descriptionTooLong", levels(160L, null)));
        Map<String, Map<String, List<Long>>> declared = new HashMap<>();
        thresholdsOfTypes().forEach((type, checks) -> {
            Map<String, List<Long>> byCheck = new HashMap<>();
            checks.forEach((id, pair) -> byCheck.put(id, levels(pair[0], pair[1])));
            declared.put(type, byCheck);
        });
        assertEquals(shipped, declared);
        assertEquals(
                30,
                Files.readAllLines(Path.of("src/main/resources/META-INF/definitions.cnd")).stream()
                        .filter(line -> THRESHOLD.matcher(line).matches())
                        .count());
    }

    private static List<Long> levels(Long minor, Long major) {
        return Arrays.asList(minor, major);
    }

    @Test
    void eachNumberOrFlagOfAGroupTypeHasADefault() throws IOException {
        Pattern setting = Pattern.compile("^ - (\\w+) \\((long|boolean)\\).*");
        Pattern withDefault = Pattern.compile("^ - \\w+ \\((long|boolean)\\) = [\\w.-]+ autocreated$");
        for (String line : Files.readAllLines(Path.of("src/main/resources/META-INF/definitions.cnd"))) {
            if (setting.matcher(line).matches() && !THRESHOLD.matcher(line).matches()) {
                assertTrue(withDefault.matcher(line).matches(), line);
            }
        }
    }

    @Test
    void noCheckTakesTheNameOfAPropertyOfEveryGroup() throws IOException {
        Pattern property = Pattern.compile("^ - '?([\\w-]+)'? \\(.*");
        List<String> common = new ArrayList<>();
        boolean inCheckGroup = false;
        for (String line : Files.readAllLines(Path.of("src/main/resources/META-INF/definitions.cnd"))) {
            if (line.startsWith("[")) {
                inCheckGroup = line.startsWith("[contentgovernance:checkGroup]");
            } else if (inCheckGroup) {
                Matcher matcher = property.matcher(line);
                if (matcher.matches()) {
                    common.add(matcher.group(1));
                }
            }
        }
        assertTrue(common.contains("excludedSites"), "contentgovernance:checkGroup has no excludedSites");
        for (Inspector inspector : MessagesTest.INSPECTORS) {
            for (String name : common) {
                assertTrue(
                        !inspector.checkIds().contains(name),
                        inspector.getClass().getSimpleName() + " has a check " + name);
            }
        }
    }

    @Test
    void theChecksOfTheGroupTypesDefaultToTheSeveritiesThatJahiaShips() throws IOException {
        Map<String, Map<String, List<String>>> shipped = Map.ofEntries(
                Map.entry(
                        "contentgovernance:wcagA",
                        Map.of(
                                "major",
                                List.of(
                                        "aria-input-field-name",
                                        "aria-tab-name",
                                        "aria-toggle-field-name",
                                        "aria-tooltip-name",
                                        "aria-prohibited-attr",
                                        "aria-required-attr",
                                        "link-in-text-block",
                                        "label",
                                        "select-name",
                                        "nested-interactive",
                                        "html-has-lang",
                                        "html-lang-valid",
                                        "aria-hidden-focus",
                                        "button-name",
                                        "input-button-name",
                                        "link-name",
                                        "marquee",
                                        "duplicate-id-aria",
                                        "p-as-heading",
                                        "definition-list",
                                        "dlitem",
                                        "listitem",
                                        "list",
                                        "table-fake-caption",
                                        "object-alt",
                                        "svg-img-alt",
                                        "video-caption",
                                        "area-alt",
                                        "document-title",
                                        "frame-title-unique",
                                        "frame-title",
                                        "input-image-alt",
                                        "image-alt",
                                        "role-img-alt",
                                        "blink",
                                        "meta-refresh"),
                                "minor",
                                List.of(
                                        "aria-conditional-attr",
                                        "aria-valid-attr",
                                        "aria-valid-attr-value",
                                        "aria-command-name",
                                        "aria-meter-name",
                                        "aria-progressbar-name",
                                        "aria-roles",
                                        "aria-required-parent",
                                        "aria-required-children",
                                        "aria-deprecated-role",
                                        "aria-allowed-attr",
                                        "aria-braille-equivalent",
                                        "form-field-multiple-labels",
                                        "frame-focusable-content",
                                        "bypass",
                                        "scrollable-region-focusable",
                                        "html-xml-lang-mismatch",
                                        "summary-name",
                                        "label-content-name-mismatch",
                                        "td-has-header",
                                        "td-headers-attr",
                                        "th-has-data-cells",
                                        "server-side-image-map"),
                                "disabled",
                                List.of("aria-hidden-body", "no-autoplay-audio"))),
                Map.entry(
                        "contentgovernance:wcagAA",
                        Map.of(
                                "major",
                                List.of("color-contrast", "valid-lang"),
                                "minor",
                                List.of(
                                        "autocomplete-valid",
                                        "meta-viewport",
                                        "css-orientation-lock",
                                        "avoid-inline-spacing"))),
                Map.entry(
                        "contentgovernance:a11yBestPractices",
                        Map.of(
                                "major",
                                List.of(
                                        "aria-text",
                                        "accesskeys",
                                        "landmark-no-duplicate-main",
                                        "landmark-main-is-top-level"),
                                "minor",
                                List.of(
                                        "aria-dialog-name",
                                        "aria-allowed-role",
                                        "aria-treeitem-name",
                                        "presentation-role-conflict",
                                        "region",
                                        "focus-order-semantics",
                                        "tabindex",
                                        "skip-link",
                                        "landmark-banner-is-top-level",
                                        "landmark-contentinfo-is-top-level",
                                        "landmark-one-main",
                                        "landmark-no-duplicate-banner",
                                        "landmark-no-duplicate-contentinfo",
                                        "landmark-unique",
                                        "meta-viewport-large"),
                                "disabled",
                                List.of("frame-tested", "hidden-content"))),
                Map.entry(
                        "contentgovernance:seoBestPractices",
                        Map.of(
                                "major",
                                List.of("empty-heading", "page-has-heading-one"),
                                "minor",
                                List.of("heading-order"))),
                Map.entry(
                        "contentgovernance:writingBestPractices",
                        Map.of(
                                "major",
                                List.of("label-title-only", "empty-table-header"),
                                "minor",
                                List.of("table-duplicate-name", "scope-attr-valid", "image-redundant-alt"))),
                Map.entry(
                        SeoInspector.GROUP_NODE_TYPE,
                        Map.of(
                                "major",
                                List.of("indexable", "canonical", "structuredDataValid"),
                                "minor",
                                List.of("followLinks", "openGraph", "structuredData", "dateModified"))),
                Map.entry(
                        "contentgovernance:site",
                        Map.of(
                                "major",
                                List.of("invalidSitemap", "robotsPresent", "namedInRobots"),
                                "minor",
                                List.of("llmsPresent"))),
                Map.entry(
                        "contentgovernance:links",
                        Map.of("major", List.of("broken"), "minor", List.of("hardcodedUrls", "mixedContent"))),
                Map.entry("contentgovernance:translations", Map.of("minor", List.of("missingTranslations"))),
                Map.entry(
                        "contentgovernance:ecodesign",
                        Map.of(
                                "minor",
                                List.of("oversizedImages", "autoplay", "imageDimensions", "lazyLoading"),
                                "disabled",
                                List.of("imageFormats"))));
        Map<String, Map<String, String>> expected = new HashMap<>();
        shipped.forEach((type, severities) -> severities.forEach((severity, ids) -> ids.forEach(
                id -> expected.computeIfAbsent(type, key -> new HashMap<>()).put(id, severity))));
        Map<String, Map<String, String>> declared = new HashMap<>();
        String type = null;
        for (String line : Files.readAllLines(Path.of("src/main/resources/META-INF/definitions.cnd"))) {
            Matcher start = TYPE.matcher(line);
            Matcher check = CHECK.matcher(line);
            if (start.matches()) {
                type = start.group(1);
            } else if (check.matches()) {
                declared.computeIfAbsent(type, key -> new HashMap<>()).put(check.group(1), check.group(2));
            }
        }
        assertEquals(expected, declared);
        assertTrue(Files.readAllLines(Path.of("src/main/resources/META-INF/definitions.cnd"))
                .contains(" - checkExternalLinks (boolean) = true autocreated"));
        List<String> all = AxeInspector.GROUP_NODE_TYPES.stream()
                .flatMap(axeType -> declared.get(axeType).keySet().stream())
                .sorted()
                .toList();
        assertEquals(AxeInspector.CHECKS.stream().sorted().toList(), all);
        assertEquals(96, all.size());
    }

    @Test
    void theBundleOfTheGroupTypesIsAscii() throws IOException {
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

    /** Null for a level that is off. */
    private static Map<String, Map<String, Long[]>> thresholdsOfTypes() throws IOException {
        Map<String, Map<String, Long[]>> thresholds = new HashMap<>();
        String type = null;
        for (String line : Files.readAllLines(Path.of("src/main/resources/META-INF/definitions.cnd"))) {
            Matcher start = TYPE.matcher(line);
            Matcher threshold = THRESHOLD.matcher(line);
            if (start.matches()) {
                type = start.group(1);
            } else if (line.startsWith("[")) {
                type = null;
            } else if (type != null && threshold.matches()) {
                Long[] pair = thresholds
                        .computeIfAbsent(type, key -> new HashMap<>())
                        .computeIfAbsent(threshold.group(1), key -> new Long[2]);
                pair["Minor".equals(threshold.group(2)) ? 0 : 1] =
                        threshold.group(3) == null ? null : Long.valueOf(threshold.group(3));
            }
        }
        return thresholds;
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
