package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.jahia.community.contentgovernance.api.Subject;
import org.junit.jupiter.api.Test;

class DraftSubjectTest {

    private final Subject saved = new Subject() {
        @Override
        public String nodeUuid() {
            return "node";
        }

        @Override
        public String language() {
            return "en";
        }

        @Override
        public boolean isNodeType(String type) {
            return type.equals("jnt:text");
        }

        @Override
        public List<String> values(String name) {
            return Map.of(
                            "text",
                            List.of("saved"),
                            "title",
                            List.of("kept"),
                            "jcr:primaryType",
                            List.of("jnt:text"),
                            "jcr:mixinTypes",
                            List.of("jmix:renderable"))
                    .getOrDefault(name, List.of());
        }
    };

    @Test
    void readsTheDraftValuesOverTheSavedOnesAndAddsTheDraftTypes() {
        Subject draft = new DraftSubject(
                saved, "en", null, List.of("jmix:tagged"), "jmix:tagged"::equals, Map.of("text", List.of("draft")));

        assertEquals("node", draft.nodeUuid());
        assertEquals("draft", draft.property("text"));
        assertEquals("kept", draft.property("title"));
        assertTrue(draft.isNodeType("jnt:text"));
        assertTrue(draft.isNodeType("jmix:tagged"));
        assertFalse(draft.isNodeType("jnt:page"));
        assertEquals(List.of("jnt:text"), draft.values("jcr:primaryType"));
        assertEquals(List.of("jmix:renderable", "jmix:tagged"), draft.values("jcr:mixinTypes"));
    }

    @Test
    void readsOnlyTheDraftOfANewNode() {
        Subject draft = new DraftSubject(
                null, "en", "jnt:text", List.of(), "jnt:text"::equals, Map.of("text", List.of("draft")));

        assertNull(draft.nodeUuid());
        assertEquals("draft", draft.property("text"));
        assertTrue(draft.values("title").isEmpty());
        assertTrue(draft.isNodeType("jnt:text"));
        assertEquals(List.of("jnt:text"), draft.values("jcr:primaryType"));
        assertTrue(draft.values("jcr:mixinTypes").isEmpty());
    }
}
