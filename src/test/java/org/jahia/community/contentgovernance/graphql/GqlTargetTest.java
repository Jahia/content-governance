package org.jahia.community.contentgovernance.graphql;

import static org.junit.jupiter.api.Assertions.assertNull;

import javax.jcr.AccessDeniedException;
import javax.jcr.ItemNotFoundException;
import org.jahia.community.contentgovernance.api.Target;
import org.junit.jupiter.api.Test;

class GqlTargetTest {

    private static final String UUID = "0f6b6a4c-1d2e-4f3a-9b8c-7d6e5f4a3b2c";

    @Test
    void aNodeThatIsGoneNullsOnlyTheNodeOfItsTarget() {
        GqlTarget target = new GqlTarget(Target.property(UUID, "jcr:title", "en"), uuid -> {
            throw new ItemNotFoundException(uuid);
        });

        assertNull(target.getNode());
        assertNull(target.getPropertyDefinition());
    }

    @Test
    void aNodeThatTheReaderCannotReadHasNoNode() {
        GqlTarget target = new GqlTarget(Target.node(UUID), uuid -> {
            throw new AccessDeniedException(uuid);
        });

        assertNull(target.getNode());
    }

    @Test
    void aTargetWithNoNodeOrNoPropertyReadsNoRepository() {
        GqlTarget.Nodes none = uuid -> {
            throw new AssertionError("read " + uuid);
        };

        assertNull(new GqlTarget(Target.node(null), none).getNode());
        assertNull(new GqlTarget(Target.node(UUID), none).getPropertyDefinition());
    }
}
