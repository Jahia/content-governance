package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import org.jahia.community.contentgovernance.api.Origin;
import org.junit.jupiter.api.Test;

class GqlOriginTest {

    @Test
    void mirrorsEveryOriginUnderItsName() {
        assertEquals(Origin.values().length, GqlOrigin.values().length);
        for (Origin origin : Origin.values()) {
            assertEquals(origin.name(), GqlOrigin.of(origin).name());
            assertEquals(origin, GqlOrigin.of(origin).origin());
        }
        Arrays.stream(GqlOrigin.values()).forEach(value -> assertEquals(value, GqlOrigin.of(value.origin())));
    }
}
