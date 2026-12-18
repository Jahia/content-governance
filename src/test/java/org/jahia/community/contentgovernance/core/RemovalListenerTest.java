package org.jahia.community.contentgovernance.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import javax.jcr.observation.Event;
import org.junit.jupiter.api.Test;

class RemovalListenerTest {

    private static Event event(int type, String id) {
        return event(type, id, "/sites/digitall/home/" + id);
    }

    private static Event event(int type, String id, String path) {
        return new Event() {
            @Override
            public int getType() {
                return type;
            }

            @Override
            public String getPath() {
                return path;
            }

            @Override
            public String getUserID() {
                return "root";
            }

            @Override
            public String getIdentifier() {
                return id;
            }

            @Override
            public Map getInfo() {
                return Map.of();
            }

            @Override
            public String getUserData() {
                return null;
            }

            @Override
            public long getDate() {
                return 0;
            }
        };
    }

    @Test
    void keepsTheIssuesOfAMovedPage() throws Exception {
        List<Event> events = List.of(
                event(Event.NODE_REMOVED, "moved"),
                event(Event.NODE_ADDED, "moved"),
                event(Event.NODE_MOVED, "moved"),
                event(Event.NODE_REMOVED, "deleted"),
                event(Event.NODE_REMOVED, "child-of-deleted"),
                event(Event.NODE_ADDED, "created"));
        assertEquals(
                Map.of(
                        "deleted",
                        "/sites/digitall/home/deleted",
                        "child-of-deleted",
                        "/sites/digitall/home/child-of-deleted"),
                RemovalListener.removed(events));
    }

    @Test
    void takesANodeInTheContentFoldersOfASiteForAPossibleGroup() {
        assertTrue(RemovalListener.isGroup(
                "/sites/systemsite/contents/content-governance/page-level/seo/meta-description"));
        assertTrue(RemovalListener.isGroup("/sites/digitall/contents/content-governance/site-level/sitemap"));
        assertFalse(RemovalListener.isGroup("/sites/digitall/contents/forbidden-terms"));
        assertFalse(RemovalListener.isGroup("/sites/digitall/contents/content-governance"));
        assertFalse(RemovalListener.isGroup("/sites/digitall/contents/content-governance/page-level"));
        assertFalse(RemovalListener.isGroup("/sites/digitall/home/about"));
    }
}
