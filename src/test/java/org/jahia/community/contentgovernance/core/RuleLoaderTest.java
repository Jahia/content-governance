package org.jahia.community.contentgovernance.core;

import org.jahia.community.contentgovernance.api.Severity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RuleLoaderTest {

    @Test
    void enablesTheMajorAndMinorChecksAndSkipsTheDisabledAndMissingOnes() {
        Map<String, Severity> checks = RuleLoader.checks(List.of("a", "b", "c", "d"),
                Map.of("a", List.of("major"), "b", List.of("minor"), "c", List.of("disabled"), "other", List.of("major")));

        assertEquals(Map.of("a", Severity.MAJOR, "b", Severity.MINOR), checks);
    }
}
