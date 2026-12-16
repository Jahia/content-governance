package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import org.jahia.community.contentgovernance.api.Severity;
import org.junit.jupiter.api.Test;

class GqlSeverityTest {

    @Test
    void mirrorsEverySeverityUnderItsName() {
        assertEquals(Severity.values().length, GqlSeverity.values().length);
        for (Severity severity : Severity.values()) {
            assertEquals(severity.name(), GqlSeverity.of(severity).name());
            assertEquals(severity, GqlSeverity.of(severity).severity());
        }
        Arrays.stream(GqlSeverity.values()).forEach(value -> assertEquals(value, GqlSeverity.of(value.severity())));
    }
}
